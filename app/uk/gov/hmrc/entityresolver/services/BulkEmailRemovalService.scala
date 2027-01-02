/*
 * Copyright 2026 HM Revenue & Customs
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

package uk.gov.hmrc.entityresolver.services

import play.api
import play.api.http.Status.{ CONFLICT, NOT_FOUND, OK, PRECONDITION_FAILED }
import play.api.{ Logger, mvc }
import uk.gov.hmrc.entityresolver.models.{ BulkEmailRemoval, Entity, FraudEmailPayload, FraudEmailPayloadStatus }
import uk.gov.hmrc.entityresolver.repository.{ BulkEmailRemovalRepository, EntityRepository }
import uk.gov.hmrc.play.audit.http.connector.AuditConnector
import play.api.libs.json.{ Format, Json }
import play.api.mvc.{ Result, Results }
import play.api.mvc.Results.{ BadRequest, Conflict, InternalServerError, NoContent, NotFound, Ok, PreconditionFailed, Unauthorized }
import uk.gov.hmrc.domain.TaxIds.TaxIdWithName
import uk.gov.hmrc.domain.{ Nino, SaUtr }
import uk.gov.hmrc.play.audit.model.DataEvent
import uk.gov.hmrc.play.audit.model.EventTypes.Succeeded

import javax.inject.{ Inject, Named, Singleton }
import scala.concurrent.{ ExecutionContext, Future }
import uk.gov.hmrc.entityresolver.controllers.routes
import uk.gov.hmrc.http.HeaderCarrier

import scala.util.{ Failure, Success, Try }

@Singleton
class BulkEmailRemovalService @Inject() (
  optOutService: ManualOptOutService,
  repository: BulkEmailRemovalRepository,
  entityRepository: EntityRepository,
  auditConnector: AuditConnector,
  @Named("appName") appName: String
)(implicit ec: ExecutionContext) {

  private val logger = Logger(getClass.getName)
  given hc: HeaderCarrier = HeaderCarrier()

  def findEmailRecordByTaxIdsAndEmail(emailRecord: FraudEmailPayload): Future[Result] =
    repository
      .findBy(emailRecord)
      .map {
        case Some(emailRemovalRecord) => Ok(Json.toJson(emailRemovalRecord.item))
        case _                        => NotFound
      }
      .recover { case ex: Exception =>
        logger.error(s"Error occurred while retrieving the record for ${emailRecord.email}")
        InternalServerError
      }

  def createEmailRecord(emailRecord: BulkEmailRemoval): Future[Results.Status] =
    repository
      .insertOne(emailRecord)
      .map {
        case true =>
          auditConnector.sendEvent(
            DataEvent(
              appName,
              auditType = Succeeded,
              tags = Map("transactionName" -> "Fraud email record creation"),
              detail = Map("nino" -> emailRecord.nino, "sautr" -> emailRecord.sautr, "email" -> emailRecord.emailId)
            )
          )

          Ok
        case _ =>
          logger.error(s"Error occurred while creating the record for ${emailRecord.emailId}")
          InternalServerError
      }
      .recover { case ex: Exception =>
        logger.error(
          s"Error occurred while creating the record for ${emailRecord.emailId} and exception is :: ${ex.getMessage}"
        )
        InternalServerError
      }

  def updateEmailRecordReason(emailRecordWithStatus: FraudEmailPayloadStatus): Future[Results.Status] =
    repository
      .updateReason(emailRecordWithStatus)
      .map {
        case true => Ok
        case _    => NotFound
      }
      .recover { case ex: Exception =>
        logger.error(
          s"Error occurred while updating the reason for ${emailRecordWithStatus.fraudEmailPayload.email}"
        )

        InternalServerError
      }

  def processOutstandingItemAsUnit(implicit tFormat: Format[BulkEmailRemoval]): Future[Unit] =
    processOutstandingItem().map(_ => ())

  private def processOutstandingItem()(implicit tFormat: Format[BulkEmailRemoval]): Future[Result] =
    repository.pullOutstanding().flatMap {
      case None                                => Future(NoContent)
      case Some(item) if item.failureCount > 4 =>
        // auditConnector.sendEvent().createAuditEvent(item.id.toString, item.item.alert, "permanently-failed")
        repository.markPermFailed(item.id).map(_ => NoContent)

      case Some(item) =>
        val bulkEmailRemovalItem = item.item

        processFraudEmailPayload(
          FraudEmailPayload(bulkEmailRemovalItem.nino, bulkEmailRemovalItem.sautr, bulkEmailRemovalItem.emailId)
        )
          .recoverWith { case ex: Exception =>
            repository.markPermFailed(item.id).map(_ => NoContent)
          }
    }

  private def processFraudEmailPayload(fraudEmailRecord: FraudEmailPayload): Future[Result] =
    createTaxIds(fraudEmailRecord.nino, fraudEmailRecord.sautr)
      .map { taxIds =>
        processTaxIdsForFraudEmail(taxIds, fraudEmailRecord.email)
      }
      .getOrElse(Future.successful(InternalServerError("Invalid Nino")))

  private def createTaxIds(nino: String, sautr: String): Either[Throwable, Set[TaxIdWithName]] = {
    val result: Try[Nino] = Try(Nino(nino))

    result match {
      case Success(validNino) => Right(Set(validNino, SaUtr(sautr)))
      case Failure(exception) => Left(exception)
    }
  }

  private def processTaxIdsForFraudEmail(
    taxIds: Set[TaxIdWithName],
    email: String
  )(implicit hc: HeaderCarrier) = {
    val result: Future[Future[Result]] = for {
      entities: Option[Entity] <- entityRepository.findByAll(taxIds)
    } yield entities match {
      case Some(entity) => optOutService.fraudEmailOptOut(entity, email)
      case _            => Future.successful(PreconditionFailed)
    }

    result.flatten.map { response =>
      response.header.status match {
        case OK                  => audit(transactionStatus = true, taxIds, "Opted out", Some(email))
        case CONFLICT            => audit(transactionStatus = true, taxIds, "Already opted out", Some(email))
        case NOT_FOUND           => audit(transactionStatus = true, taxIds, "No preference", Some(email))
        case PRECONDITION_FAILED => audit(transactionStatus = false, taxIds, "No EntityId", Some(email))
        case _                   =>
      }

      response
    }
  }

  private def audit(
    transactionStatus: Boolean,
    taxIds: Set[TaxIdWithName],
    reason: String,
    email: Option[String] = None
  )(implicit
    hc: HeaderCarrier
  ) =
    optOutService.audit(transactionStatus, taxIds, reason, email)
}
