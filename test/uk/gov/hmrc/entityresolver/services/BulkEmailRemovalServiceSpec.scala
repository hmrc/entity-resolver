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

import org.mongodb.scala.bson.ObjectId
import org.scalatest.concurrent.ScalaFutures
import org.scalatestplus.mockito.MockitoSugar
import org.scalatestplus.play.PlaySpec
import org.scalatestplus.play.guice.GuiceOneAppPerSuite
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.libs.json.Json
import play.api.mvc.Result
import uk.gov.hmrc.entityresolver.models.{ BulkEmailRemoval, EmailRemovalStatus, FraudEmailPayload, FraudEmailPayloadStatus }
import uk.gov.hmrc.entityresolver.repository.BulkEmailRemovalRepository
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.mongo.test.MongoSupport
import uk.gov.hmrc.play.audit.http.connector.AuditConnector
import utils.TestData.{ TEST_EMAIL, TEST_NINO_STRING, TEST_SAUTR_STRING }
import play.api.test.Helpers.*
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.when
import uk.gov.hmrc.entityresolver.TestData.TEST_REASON
import uk.gov.hmrc.mongo.workitem.{ ProcessingStatus, WorkItem }

import java.time.Instant
import scala.concurrent.{ ExecutionContext, Future }

class BulkEmailRemovalServiceSpec
    extends PlaySpec with GuiceOneAppPerSuite with MockitoSugar with ScalaFutures with MongoSupport {
  spec =>

  "findEmailRecordByTaxIdsAndEmail" should {
    "return OK when a matching record is found" in new TestCase {
      val workItem = WorkItem[BulkEmailRemoval](
        new ObjectId(),
        receivedAt = Instant.now(),
        updatedAt = Instant.now(),
        availableAt = Instant.now(),
        status = ProcessingStatus.InProgress,
        failureCount = 0,
        item = bulkEmailRemoval
      )

      when(mockRepository.findBy(any)(any)).thenReturn(Future.successful(Some(workItem)))

      val result: Future[Result] = service.findEmailRecordByTaxIdsAndEmail(fraudEmailPayload)

      status(result) mustBe OK
      contentAsJson(result) mustBe Json.toJson(bulkEmailRemoval)
    }

    "return NOT_FOUND when a matching record is not found" in new TestCase {
      when(mockRepository.findBy(any)(any)).thenReturn(Future.successful(None))

      val result: Future[Result] = service.findEmailRecordByTaxIdsAndEmail(fraudEmailPayload)

      status(result) mustBe NOT_FOUND
    }

    "return INTERNAL_SERVER_ERROR when error occurs" in new TestCase {
      when(mockRepository.findBy(any)(any)).thenReturn(Future.failed(RuntimeException("error occurred")))

      val result: Future[Result] = service.findEmailRecordByTaxIdsAndEmail(fraudEmailPayload)

      status(result) mustBe INTERNAL_SERVER_ERROR
    }
  }

  "createEmailRecord" should {
    "return OK when record is successfully created" in new TestCase {
      when(mockRepository.insertOne(any)(any)).thenReturn(Future.successful(true))

      val result: Future[Result] = service.createEmailRecord(bulkEmailRemoval)

      status(result) mustBe OK
    }

    "return INTERNAL_SERVER_ERROR when server error occurs while creating the record" in new TestCase {
      when(mockRepository.insertOne(any)(any)).thenReturn(Future.failed(RuntimeException("error occurred")))

      val result: Future[Result] = service.createEmailRecord(bulkEmailRemoval)

      status(result) mustBe INTERNAL_SERVER_ERROR
    }
  }

  "updateEmailRecordStatus" should {
    "return OK when a matching record is found and updated" in new TestCase {
      when(mockRepository.updateRecordStatus(any)(any)).thenReturn(Future.successful(true))

      val result: Future[Result] = service.updateEmailRecordStatus(fraudEmailPayloadStatus)

      status(result) mustBe OK
    }

    "return NOT_FOUND when the record could not be updated" in new TestCase {
      when(mockRepository.updateRecordStatus(any)(any)).thenReturn(Future.successful(false))

      val result: Future[Result] = service.updateEmailRecordStatus(fraudEmailPayloadStatus)

      status(result) mustBe NOT_FOUND
    }

    "return INTERNAL_SERVER_ERROR when error occurs while updating the record" in new TestCase {
      when(mockRepository.updateRecordStatus(any)(any))
        .thenReturn(Future.failed(RuntimeException("error occurred")))

      val result: Future[Result] = service.updateEmailRecordStatus(fraudEmailPayloadStatus)

      status(result) mustBe INTERNAL_SERVER_ERROR
    }
  }

  trait TestCase {
    implicit val hc: HeaderCarrier = HeaderCarrier()
    implicit val ec: ExecutionContext = ExecutionContext.global

    val fraudEmailPayload = FraudEmailPayload(TEST_NINO_STRING, TEST_SAUTR_STRING, TEST_EMAIL)
    val fraudEmailPayloadStatus =
      FraudEmailPayloadStatus(EmailRemovalStatus.InProgress, Some(TEST_REASON), fraudEmailPayload)

    val bulkEmailRemoval =
      BulkEmailRemoval(
        _id = new ObjectId(),
        nino = TEST_NINO_STRING,
        sautr = TEST_SAUTR_STRING,
        emailId = TEST_EMAIL,
        status = EmailRemovalStatus.InProgress,
        uploadedUserId = TEST_EMAIL,
        dateUploaded = Instant.now()
      )

    val mockRepository: BulkEmailRemovalRepository = mock[BulkEmailRemovalRepository]
    val mockAuditConnector: AuditConnector = mock[AuditConnector]

    val app: Application = new GuiceApplicationBuilder()
      .overrides(bind[BulkEmailRemovalRepository].toInstance(mockRepository))
      .overrides(bind[AuditConnector].toInstance(mockAuditConnector))
      .configure("metrics.enabled" -> false)
      .configure("auditing.enabled" -> false)
      .configure("metrics.graphite.enabled" -> false)
      .build()

    val service: BulkEmailRemovalService = app.injector.instanceOf[BulkEmailRemovalService]
  }
}
