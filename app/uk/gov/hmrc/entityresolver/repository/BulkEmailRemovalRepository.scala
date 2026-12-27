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
import org.mongodb.scala.model.{ IndexModel, IndexOptions, Indexes, UpdateOptions, Updates }
import play.api.Logger
import uk.gov.hmrc.entityresolver.models.{ BulkEmailRemoval, EmailRemovalStatus, FraudEmailPayload, FraudEmailPayloadStatus }
import uk.gov.hmrc.mongo.MongoComponent
import uk.gov.hmrc.mongo.play.json.PlayMongoRepository
import com.mongodb.client.model.Filters
import org.bson.conversions.Bson

import scala.concurrent.{ ExecutionContext, Future }
import javax.inject.{ Inject, Singleton }

@Singleton
class BulkEmailRemovalRepository @Inject() (mongoComponent: MongoComponent)(implicit ec: ExecutionContext)
    extends PlayMongoRepository[BulkEmailRemoval](
      mongoComponent,
      "bulkEmailRemovalDetails",
      BulkEmailRemoval.bulkEmailRemovalFormat,
      Seq(
        IndexModel(Indexes.ascending("nino", "sautr"), IndexOptions().name("taxIdsUnique").unique(true)),
        IndexModel(Indexes.ascending("uploadedUerId"), IndexOptions().name("uploadedUerId").sparse(true)),
        IndexModel(Indexes.ascending("dateUploaded"), IndexOptions().name("dateUploaded").sparse(true)),
        IndexModel(Indexes.ascending("emailId"), IndexOptions().name("emailId"))
      )
    ) {

  private val logger = Logger(getClass.getName)

  def findBy(emailRecord: FraudEmailPayload)(implicit ec: ExecutionContext): Future[Option[BulkEmailRemoval]] = {
    val filters = Filters.and(
      Filters.eq("nino", emailRecord.nino),
      Filters.eq("sautr", emailRecord.sautr),
      Filters.eq("emailId", emailRecord.email)
    )

    collection.find(filters).first().toFuture().map(Option(_))
  }

  def insertOne(emailRecord: BulkEmailRemoval)(implicit ec: ExecutionContext): Future[Boolean] =
    collection.insertOne(document = emailRecord).toFuture().map { _ =>
      logger.info(s"[BulkEmailRemoval] insert successful for emailId : ${emailRecord.emailId}")
      true
    }

  def updateRecordStatus(emailRecordWithStatus: FraudEmailPayloadStatus)(implicit
    ec: ExecutionContext
  ): Future[Boolean] = {
    val filters = Filters.and(
      Filters.eq("nino", emailRecordWithStatus.fraudEmailPayload.nino),
      Filters.eq("sautr", emailRecordWithStatus.fraudEmailPayload.sautr),
      Filters.eq("emailId", emailRecordWithStatus.fraudEmailPayload.email)
    )

    val updates: Bson = Updates.set("status", emailRecordWithStatus.status.value)

    collection
      .updateOne(filters, updates, UpdateOptions().upsert(false))
      .toFuture()
      .map(_.getModifiedCount > 0)
  }
}
