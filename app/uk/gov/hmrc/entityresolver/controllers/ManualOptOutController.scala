/*
 * Copyright 2024 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package uk.gov.hmrc.entityresolver.controllers

import play.api.libs.json.{ JsValue, Json }
import play.api.mvc.{ Action, AnyContent, ControllerComponents, Request, Result }
import uk.gov.hmrc.domain.TaxIds.TaxIdWithName
import uk.gov.hmrc.domain.{ HmrcMtdItsa, Nino, SaUtr }
import uk.gov.hmrc.entityresolver.models.{ Entity, FraudEmailPayload }
import uk.gov.hmrc.entityresolver.models.FraudEmailPayload.fraudEmailFormats
import uk.gov.hmrc.entityresolver.repository.EntityRepository
import uk.gov.hmrc.entityresolver.services.ManualOptOutService
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.bootstrap.backend.controller.BackendController

import javax.inject.{ Inject, Singleton }
import scala.concurrent.{ ExecutionContext, Future }
import scala.util.{ Failure, Success, Try }

@Singleton
class ManualOptOutController @Inject() (
  entityRepository: EntityRepository,
  optOutService: ManualOptOutService,
  cc: ControllerComponents
)(implicit ec: ExecutionContext)
    extends BackendController(cc) {

  def manualOptOut(regime: String, id: String): Action[AnyContent] = Action.async { implicit request =>
    createTaxId(regime, id)
      .map { errorOrTaxId =>
        errorOrTaxId
          .map { taxId =>
            processTaxId(taxId)
          }
          .getOrElse(
            Future
              .successful(InternalServerError(Json.obj("reason" -> s"unparseable request $regime/$id")))
          )
      }
      .getOrElse(
        Future.successful(NotFound(Json.obj("reason" -> s"The regime $regime supplied is not supported.")))
      )

  }

  def fraudEmailManualOptOut(): Action[JsValue] = Action.async(parse.json) { implicit request =>
    withJsonBody[FraudEmailPayload] {
      case fraudEmailPayload if fraudEmailPayload.isPayloadValid =>
        createTaxIds(fraudEmailPayload.nino, fraudEmailPayload.sautr)
          .map { taxIds =>
            processTaxIdsForFraudEmail(taxIds, fraudEmailPayload.email)
          }
          .getOrElse(Future.successful(InternalServerError("Invalid Nino")))

      case _ => Future.successful(InternalServerError("Invalid Request"))
    }

  }

  private def processTaxId(
    taxId: TaxIdWithName
  )(implicit hc: HeaderCarrier, request: Request[AnyContent]) =
    entityRepository
      .findBy(taxId)
      .flatMap {
        case Some(entity) => optOutService.optOut(entity)
        case None         => Future.successful(PreconditionFailed)
      }
      .map { response =>
        response.header.status match {
          case OK                  => audit(transactionStatus = true, taxId, "Opted out")
          case CONFLICT            => audit(transactionStatus = true, taxId, "Already opted out")
          case NOT_FOUND           => audit(transactionStatus = true, taxId, "No preference")
          case PRECONDITION_FAILED => audit(transactionStatus = false, taxId, "No EntityId")
          case _                   =>
        }
        response
      }

  private def processTaxIdsForFraudEmail(
    taxIds: Set[TaxIdWithName],
    email: String
  )(implicit hc: HeaderCarrier) = {
    val result: Future[Future[Result]] = for {
      entities: Seq[Entity] <- entityRepository.findByAny(taxIds)
    } yield entities match {
      case entities if entities.size == 1 => optOutService.fraudEmailOptOut(entities.head, email)
      case entities if entities.size > 1 => Future.successful(NotImplemented) // To be implemented in upcoming scenarios
      case _                             => Future.successful(PreconditionFailed)
    }

    val taxIdForAuditLog = taxIds.find(taxId => taxId.name == "nino").getOrElse(taxIds.head)

    result.flatten.map { response =>
      response.header.status match {
        case OK                  => audit(transactionStatus = true, taxIdForAuditLog, "Opted out", Some(email))
        case CONFLICT            => audit(transactionStatus = true, taxIdForAuditLog, "Already opted out", Some(email))
        case NOT_FOUND           => audit(transactionStatus = true, taxIdForAuditLog, "No preference", Some(email))
        case PRECONDITION_FAILED => audit(transactionStatus = false, taxIdForAuditLog, "No EntityId", Some(email))
        case _                   =>
      }

      response
    }
  }

  private def createTaxId(regime: String, id: String): Option[Either[Throwable, TaxIdWithName]] =
    regime match {
      case "sa"   => Some(Right(SaUtr(id)))
      case "paye" => Some(Try(Nino(id)).toEither)
      case "itsa" => Some(Right(HmrcMtdItsa(id)))
      case _      => None
    }

  private def createTaxIds(nino: String, sautr: String): Either[Throwable, Set[TaxIdWithName]] = {
    val result: Try[Nino] = Try(Nino(nino))

    result match {
      case Success(validNino) => Right(Set(validNino, SaUtr(sautr)))
      case Failure(exception) => Left(exception)
    }
  }

  private def audit(transactionStatus: Boolean, taxId: TaxIdWithName, reason: String, email: Option[String] = None)(
    implicit hc: HeaderCarrier
  ) =
    optOutService.audit(transactionStatus, taxId, reason, email)
}
