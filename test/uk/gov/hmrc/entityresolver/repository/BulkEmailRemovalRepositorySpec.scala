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
import org.mongodb.scala.bson.ObjectId
import org.scalatest.BeforeAndAfterEach
import org.scalatest.concurrent.{ IntegrationPatience, ScalaFutures }
import org.scalatestplus.mockito.MockitoSugar
import org.scalatestplus.play.PlaySpec
import org.scalatestplus.play.guice.GuiceOneAppPerTest
import uk.gov.hmrc.mongo.test.MongoSupport
import org.mongodb.scala.{ ObservableFuture, SingleObservableFuture }
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.entityresolver.models.{ BulkEmailRemoval, FraudEmailPayload, FraudEmailPayloadStatus }
import uk.gov.hmrc.entityresolver.models.EmailRemovalStatus.{ InProgress, NotStarted }

import scala.concurrent.ExecutionContext.Implicits.global
import scala.concurrent.Future
import java.time.Instant
import utils.TestData.*
import play.api.test.Helpers.*

class BulkEmailRemovalRepositorySpec
    extends PlaySpec with GuiceOneAppPerTest with MongoSupport with ScalaFutures with IntegrationPatience
    with MockitoSugar with BeforeAndAfterEach {

  spec =>

  "indexes" must {
    "match the expected number on ensureIndex" in new TestCase {
      repository.collection.listIndexes().toFuture().futureValue must have size 5
    }
  }

  "findBy" should {
    "find a record when it is present in the collection" in new TestCase {
      val insertResult: Boolean = await(repository.insertOne(bulkEmailRemovalRecord))

      val result1: Option[BulkEmailRemoval] = await(repository.findBy(fraudEmailRecord))
      val result2: Option[BulkEmailRemoval] = await(repository.findBy(fraudEmailRecord1))

      result1.map { emailRecord =>
        emailRecord.nino mustBe TEST_NINO_STRING
        emailRecord.sautr mustBe TEST_SAUTR_STRING
      }

      result2 mustBe empty
    }

    "return None when there is no matching record found" in new TestCase {
      val insertResult: Boolean = await(repository.insertOne(bulkEmailRemovalRecord))

      val result: Option[BulkEmailRemoval] = await(repository.findBy(fraudEmailRecord1))
      result mustBe empty
    }
  }

  "insertOne" should {
    "return true after recorder is successfully inserted" in new TestCase {
      val insertResult: Boolean = await(repository.insertOne(bulkEmailRemovalRecord1))

      insertResult mustBe true
    }
  }

  "updateRecordStatus" should {
    "return true after record is successfully updated" in new TestCase {
      val insertResult: Boolean = await(repository.insertOne(bulkEmailRemovalRecord))

      val updateResult: Boolean = await(repository.updateRecordStatus(fraudEmailRecordWithInProgressStatus))

      updateResult mustBe true

      val updatedRecord: Option[BulkEmailRemoval] = await(repository.findBy(fraudEmailRecord))

      updatedRecord.map { record =>
        record.status mustBe InProgress
      }
    }

    "return false if matching record is not found" in new TestCase {
      val insertResult: Boolean = await(repository.insertOne(bulkEmailRemovalRecord))
      val fraudEmailPayloadWithUnmatchedEmail: FraudEmailPayload =
        fraudEmailRecordWithInProgressStatus.fraudEmailPayload.copy(email = "unknown@test.com")

      val updateResult: Boolean =
        await(
          repository.updateRecordStatus(
            fraudEmailRecordWithInProgressStatus.copy(fraudEmailPayload = fraudEmailPayloadWithUnmatchedEmail)
          )
        )

      updateResult mustBe false

      val updatedRecord: Option[BulkEmailRemoval] = await(repository.findBy(fraudEmailRecord))

      updatedRecord.map { record =>
        record.status mustBe NotStarted
      }
    }
  }

  override def beforeEach(): Unit =
    mongoComponent.database.getCollection("bulkEmail").deleteMany(Filters.empty()).toFuture().futureValue

  override def afterEach(): Unit =
    mongoComponent.database.getCollection("bulkEmail").deleteMany(Filters.empty()).toFuture()

  override def fakeApplication(): Application =
    new GuiceApplicationBuilder()
      .configure("appName" -> "test-app", "metrics.enabled" -> "false")
      .build()

  trait TestCase {
    implicit val hc: HeaderCarrier = HeaderCarrier()

    val fraudEmailRecord = FraudEmailPayload(nino = TEST_NINO_STRING, sautr = TEST_SAUTR_STRING, email = TEST_EMAIL)
    val fraudEmailRecordWithInProgressStatus = FraudEmailPayloadStatus(InProgress, fraudEmailRecord)

    val fraudEmailRecord1 =
      FraudEmailPayload(nino = TEST_NINO_STRING_1, sautr = TEST_SAUTR_STRING, email = TEST_EMAIL)

    val bulkEmailRemovalRecord =
      BulkEmailRemoval(
        _id = new ObjectId(),
        nino = TEST_NINO_STRING,
        sautr = TEST_SAUTR_STRING,
        emailId = TEST_EMAIL,
        status = NotStarted,
        uploadedUserId = "test1@test.com",
        dateUploaded = Instant.now()
      )

    val bulkEmailRemovalRecord1 =
      BulkEmailRemoval(
        _id = new ObjectId(),
        nino = TEST_NINO_STRING_1,
        sautr = TEST_SAUTR_STRING,
        emailId = TEST_EMAIL,
        status = NotStarted,
        uploadedUserId = "test1@test.com",
        dateUploaded = Instant.now()
      )

    val repository: BulkEmailRemovalRepository = app.injector.instanceOf[BulkEmailRemovalRepository]
    repository.collection.deleteMany(Filters.empty()).toFuture().futureValue
  }
}
