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
import play.api.{ Logger, mvc }
import uk.gov.hmrc.entityresolver.models.{ BulkEmailRemoval, FraudEmailPayload, FraudEmailPayloadStatus }
import uk.gov.hmrc.entityresolver.repository.BulkEmailRemovalRepository
import uk.gov.hmrc.play.audit.http.connector.AuditConnector
import play.api.libs.json.{ Format, Json }
import play.api.mvc.{ Result, Results }
import play.api.mvc.Results.{ BadRequest, Conflict, InternalServerError, NoContent, NotFound, Ok, Unauthorized }
import uk.gov.hmrc.play.audit.model.DataEvent
import uk.gov.hmrc.play.audit.model.EventTypes.Succeeded

import javax.inject.{ Inject, Named, Singleton }
import scala.concurrent.{ ExecutionContext, Future }
import uk.gov.hmrc.entityresolver.controllers.routes

@Singleton
class BulkEmailRemovalService @Inject() (
  repository: BulkEmailRemovalRepository,
  auditConnector: AuditConnector,
  @Named("appName") appName: String
)(implicit ec: ExecutionContext) {

  private val logger = Logger(getClass.getName)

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

  def processOutstandingItem()(implicit tFormat: Format[BulkEmailRemoval]): Future[Result] =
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
    Future(NoContent)
}
