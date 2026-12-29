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

package uk.gov.hmrc.entityresolver.repository

import com.mongodb.client.model.Filters
import org.bson.conversions.Bson
import org.bson.types.ObjectId
import org.mongodb.scala.model.*
import play.api.Logger
import uk.gov.hmrc.entityresolver.models.{ BulkEmailRemoval, EmailRemovalStatus, FraudEmailPayload, FraudEmailPayloadStatus }
import uk.gov.hmrc.mongo.MongoComponent
import uk.gov.hmrc.mongo.play.json.PlayMongoRepository
import play.api.Configuration
import uk.gov.hmrc.mongo.workitem.WorkItemRepository
import uk.gov.hmrc.mongo.workitem.{ ProcessingStatus, WorkItem, WorkItemFields, WorkItemRepository }

import java.time.temporal.ChronoUnit
import java.time.{ Duration, Instant }
import javax.inject.{ Inject, Singleton }
import scala.concurrent.{ ExecutionContext, Future }

@Singleton
class BulkEmailRemovalRepository @Inject() (configuration: Configuration, mongoComponent: MongoComponent)(implicit
  ec: ExecutionContext
) extends WorkItemRepository[BulkEmailRemoval](
      collectionName = "bulkEmailRemovalDetails",
      mongoComponent = mongoComponent,
      itemFormat = BulkEmailRemoval.bulkEmailRemovalFormat,
      workItemFields = WorkItemFields.default,
      extraIndexes = Seq(
        IndexModel(Indexes.ascending("item.nino", "item.sautr"), IndexOptions().name("taxIdsUnique-idx").unique(true)),
        IndexModel(Indexes.ascending("item.uploadedUerId"), IndexOptions().name("uploadedUerId-idx").sparse(true)),
        IndexModel(Indexes.ascending("item.dateUploaded"), IndexOptions().name("dateUploaded-idx").sparse(true)),
        IndexModel(Indexes.ascending("item.nino"), IndexOptions().name("nino-idx")),
        IndexModel(Indexes.ascending("item.sautr"), IndexOptions().name("sautr-idx")),
        IndexModel(Indexes.ascending("item.emailId"), IndexOptions().name("emailId-idx"))
      )
    ) with BulkEmailRemovalCommands {

  private val logger = Logger(getClass.getName)
  private val defaultRetryDuration: Long = 60000

  private lazy val retryInterval: Long =
    configuration
      .getOptional[Duration]("bulk-email-removal.retryInterval")
      .map(_.toMillis)
      .getOrElse(defaultRetryDuration)

  override def now(): Instant = Instant.now()

  override def inProgressRetryAfter: Duration =
    configuration.get[Duration]("bulk-email-removal.inProgressRetryAfter")

  override def pullOutstanding(): Future[Option[WorkItem[BulkEmailRemoval]]] =
    super.pullOutstanding(failedBefore = now().minus(retryInterval, ChronoUnit.MILLIS), availableBefore = now())

  def findBy(
    emailRecord: FraudEmailPayload
  )(implicit ec: ExecutionContext): Future[Option[WorkItem[BulkEmailRemoval]]] = {
    val filters = Filters.and(
      Filters.eq("item.nino", emailRecord.nino),
      Filters.eq("item.sautr", emailRecord.sautr),
      Filters.eq("item.emailId", emailRecord.email)
    )
    collection.find(filters).toFuture().map(_.headOption)
  }

  def insertOne(emailRecord: BulkEmailRemoval)(implicit ec: ExecutionContext): Future[Boolean] =
    pushNew(item = emailRecord, availableAt = now())
      .map { _ =>
        logger.info(s"[BulkEmailRemoval] insert successful for emailId : ${emailRecord.emailId}")
        true
      }

  def updateRecordStatus(emailRecordWithStatus: FraudEmailPayloadStatus)(implicit
    ec: ExecutionContext
  ): Future[Boolean] = {
    val filters = Filters.and(
      Filters.eq("item.nino", emailRecordWithStatus.fraudEmailPayload.nino),
      Filters.eq("item.sautr", emailRecordWithStatus.fraudEmailPayload.sautr),
      Filters.eq("item.emailId", emailRecordWithStatus.fraudEmailPayload.email)
    )

    val statusUpdate: Option[Bson] = Option(Updates.set("item.status", emailRecordWithStatus.status.value))
    val reasonUpdate: Option[Bson] = emailRecordWithStatus.reason.map(reason => Updates.set("item.reason", reason))

    val updates: Bson = Updates.combine(Seq(statusUpdate, reasonUpdate).flatten: _*)

    collection
      .findOneAndUpdate(filter = filters, update = updates)
      .toFuture()
      .map(Option(_).fold[Boolean](false)(_ => true))
  }

  def markSuccess(workItemId: ObjectId): Future[Boolean] =
    super.markAs(workItemId, ProcessingStatus.Succeeded)

  def markFailed(workItemId: ObjectId): Future[Boolean] =
    super.markAs(workItemId, ProcessingStatus.Failed) // will increment retry count

  def markPermFailed(workItemId: ObjectId): Future[Boolean] =
    super.markAs(workItemId, ProcessingStatus.PermanentlyFailed) // will not be retried
}

trait BulkEmailRemovalCommands {
  def pullOutstanding(): Future[Option[WorkItem[BulkEmailRemoval]]]
}
