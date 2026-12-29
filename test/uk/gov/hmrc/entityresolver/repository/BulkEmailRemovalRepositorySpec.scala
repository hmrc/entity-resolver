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

import com.typesafe.config.ConfigFactory
import org.mongodb.scala.SingleObservableFuture
import org.scalatest.matchers.should.Matchers
import org.scalatestplus.play.PlaySpec
import uk.gov.hmrc.entityresolver.models.{ BulkEmailRemoval, FraudEmailPayload }
import uk.gov.hmrc.mongo.test.DefaultPlayMongoRepositorySupport
import play.api.Configuration
import org.scalatest.wordspec.AnyWordSpec

import scala.concurrent.Future
import java.time.Instant
import utils.TestData.*
import play.api.test.Helpers.*
import org.mongodb.scala.bson.ObjectId
import org.mongodb.scala.model.Filters
import org.scalatest.{ BeforeAndAfterEach, LoneElement }
import org.scalatest.concurrent.{ IntegrationPatience, ScalaFutures }
import uk.gov.hmrc.entityresolver.TestData.TEST_REASON

import scala.concurrent.ExecutionContext.Implicits.global
import uk.gov.hmrc.mongo.workitem.{ ProcessingStatus, WorkItem }
import uk.gov.hmrc.entityresolver.models.EmailRemovalStatus.{ InProgress, NotStarted }
import uk.gov.hmrc.entityresolver.models.{ BulkEmailRemoval, FraudEmailPayload, FraudEmailPayloadStatus }

class BulkEmailRemovalRepositorySpec
    extends AnyWordSpec with BeforeAndAfterEach with Matchers
    with DefaultPlayMongoRepositorySupport[WorkItem[BulkEmailRemoval]] with ScalaFutures with LoneElement
    with IntegrationPatience {

  self =>

  val configuration: Configuration =
    Configuration(
      "bulk-email-removal.inProgressRetryAfter" -> "10.minutes",
      "bulk-email-removal.retryInterval"        -> "5.seconds"
    )

  override def checkTtlIndex: Boolean = false

  override protected val repository: BulkEmailRemovalRepository =
    new BulkEmailRemovalRepository(
      configuration,
      mongoComponent
    )

  override def beforeEach(): Unit = {
    super.beforeEach()
    await(repository.collection.deleteMany(Filters.empty()).toFuture())
    val _ = await(repository.ensureIndexes())
  }

  "insertOne" should {
    "find a record when it is present in the collection" in new TestCase {
      val insertResult: Boolean = await(repository.insertOne(bulkEmailRemovalRecord1))

      insertResult shouldBe true
    }
  }

  "updateRecordStatus" should {
    "return true after record is successfully updated with reason" in new TestCase {
      val insertResult: Boolean = await(repository.insertOne(bulkEmailRemovalRecord))

      val updateResult: Boolean = await(repository.updateRecordStatus(fraudEmailRecordWithInProgressStatus))

      updateResult shouldBe true

      val updatedRecord: Option[WorkItem[BulkEmailRemoval]] = await(repository.findBy(fraudEmailRecord))

      updatedRecord.map { wItem =>
        wItem.item.status shouldBe InProgress
        wItem.item.reason shouldBe Some(TEST_REASON)
      }
    }

    "return true after record is successfully updated without reason" in new TestCase {
      val insertResult: Boolean = await(repository.insertOne(bulkEmailRemovalRecord))

      val updateResult: Boolean =
        await(repository.updateRecordStatus(fraudEmailRecordWithInProgressStatus.copy(reason = None)))

      updateResult shouldBe true

      val updatedRecord: Option[WorkItem[BulkEmailRemoval]] = await(repository.findBy(fraudEmailRecord))

      updatedRecord.map { wItem =>
        wItem.item.status shouldBe InProgress
        wItem.item.reason shouldBe empty
      }
    }
  }

  "findBy" should {
    "find a record when it is present in the collection" in new TestCase {
      val insertResult: Boolean = await(repository.insertOne(bulkEmailRemovalRecord))

      val result1: Option[WorkItem[BulkEmailRemoval]] = await(repository.findBy(fraudEmailRecord))
      val result2: Option[WorkItem[BulkEmailRemoval]] = await(repository.findBy(fraudEmailRecord1))

      result1.map { workItem =>
        workItem.item.nino shouldBe TEST_NINO_STRING
        workItem.item.sautr shouldBe TEST_SAUTR_STRING
        workItem.status shouldBe ProcessingStatus.ToDo
      }

      result2 shouldBe empty
    }

    "return None when there is no matching record found" in new TestCase {
      val insertResult: Boolean = await(repository.insertOne(bulkEmailRemovalRecord))

      val result: Option[WorkItem[BulkEmailRemoval]] = await(repository.findBy(fraudEmailRecord1))
      result shouldBe empty
    }
  }

  "pullAllOutstanding" should {
    "return all work items that are ready to be processed" in new TestCase {

      repository.pullOutstanding().futureValue.map { wItem =>
        wItem.status shouldBe ProcessingStatus.ToDo
      }
    }
  }

  "markSuccess" should {
    "mark the workItem correctly as Succeeded" in new TestCase {
      val insertResult: Boolean = await(repository.insertOne(bulkEmailRemovalRecord))

      val result1: Option[WorkItem[BulkEmailRemoval]] = await(repository.findBy(fraudEmailRecord))

      result1.foreach { wItem =>
        wItem.status shouldBe ProcessingStatus.ToDo
        await(repository.markSuccess(wItem.id))

        val wItemAfterUpdate = repository.findById(wItem.id).futureValue.get

        wItemAfterUpdate.status shouldBe ProcessingStatus.Succeeded
      }
    }
  }

  "markFailed" should {
    "mark the workItem correctly as Failed" in new TestCase {
      val insertResult: Boolean = await(repository.insertOne(bulkEmailRemovalRecord))

      val result1: Option[WorkItem[BulkEmailRemoval]] = await(repository.findBy(fraudEmailRecord))

      result1.map { wItem =>
        wItem.status shouldBe ProcessingStatus.ToDo
        await(repository.markFailed(wItem.id))

        val wItemAfterUpdate = repository.findById(wItem.id).futureValue.get

        wItemAfterUpdate.status shouldBe ProcessingStatus.Failed
      }
    }
  }

  "markPermFailed" should {
    "mark the workItem correctly as PermanentlyFailed" in new TestCase {
      val insertResult: Boolean = await(repository.insertOne(bulkEmailRemovalRecord))

      val result1: Option[WorkItem[BulkEmailRemoval]] = await(repository.findBy(fraudEmailRecord))

      result1.map { wItem =>
        wItem.status shouldBe ProcessingStatus.ToDo
        await(repository.markPermFailed(wItem.id))

        val wItemAfterUpdate = repository.findById(wItem.id).futureValue.get

        wItemAfterUpdate.status shouldBe ProcessingStatus.PermanentlyFailed
      }
    }
  }

  trait TestCase {
    val fraudEmailRecord = FraudEmailPayload(nino = TEST_NINO_STRING, sautr = TEST_SAUTR_STRING, email = TEST_EMAIL)
    val fraudEmailRecordWithInProgressStatus = FraudEmailPayloadStatus(InProgress, Some(TEST_REASON), fraudEmailRecord)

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
  }
}
