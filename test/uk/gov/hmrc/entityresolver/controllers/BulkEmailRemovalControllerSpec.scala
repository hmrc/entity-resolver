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

package uk.gov.hmrc.entityresolver.controllers

import org.mockito.ArgumentMatchers.any
import org.mongodb.scala.bson.ObjectId
import org.scalatest.concurrent.ScalaFutures
import org.scalatestplus.mockito.MockitoSugar
import org.scalatestplus.play.PlaySpec
import org.mockito.Mockito.{ times, verify, when }
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.libs.json.Json
import play.api.mvc.{ AnyContentAsEmpty, AnyContentAsJson, Result, Results }
import play.api.test.FakeRequest
import play.api.test.Helpers.POST
import uk.gov.hmrc.entityresolver.models.{ BulkEmailRemoval, FraudEmailPayload, FraudEmailPayloadStatus }
import uk.gov.hmrc.entityresolver.services.BulkEmailRemovalService
import play.api.test.Helpers.*
import uk.gov.hmrc.entityresolver.TestData.TEST_REASON
import uk.gov.hmrc.entityresolver.models.EmailRemovalStatus.NotStarted
import utils.TestData.{ TEST_EMAIL, TEST_NINO_STRING, TEST_SAUTR_STRING }

import java.time.Instant
import scala.concurrent.{ ExecutionContext, Future }

class BulkEmailRemovalControllerSpec extends PlaySpec with MockitoSugar with ScalaFutures {

  "retrieveEmailRecord POST /entity-resolver/bulk-email-removal/retrieve " should {

    "return BAD_REQUEST when the request payload is invalid" in new TestCase {
      implicit val request: FakeRequest[AnyContentAsJson] =
        fakeRequest(POST, routes.BulkEmailRemovalController.retrieveEmailRecord().url)
          .withJsonBody(Json.toJson(bulkEmailRemoval))

      val result: Future[Result] = route(application, request).value
      status(result) mustBe BAD_REQUEST
    }

    "return OK when record is successfully retrieved" in new TestCase {
      when(mockService.findEmailRecordByTaxIdsAndEmail(any())).thenReturn(Future.successful(Results.Ok))

      implicit val request: FakeRequest[AnyContentAsJson] =
        fakeRequest(POST, routes.BulkEmailRemovalController.retrieveEmailRecord().url)
          .withJsonBody(Json.toJson(fraudEmailPayload))

      val result: Future[Result] = route(application, request).value
      status(result) mustBe OK
    }

    "return NOT_FOUND when record is not found for the provided details" in new TestCase {
      when(mockService.findEmailRecordByTaxIdsAndEmail(any())).thenReturn(Future.successful(Results.NotFound))

      implicit val request: FakeRequest[AnyContentAsJson] =
        fakeRequest(POST, routes.BulkEmailRemovalController.retrieveEmailRecord().url)
          .withJsonBody(Json.toJson(fraudEmailPayload))

      val result: Future[Result] = route(application, request).value
      status(result) mustBe NOT_FOUND
    }

    "return INTERNAL_SERVER_ERROR when error occurred while retrieving the record" in new TestCase {
      when(mockService.findEmailRecordByTaxIdsAndEmail(any()))
        .thenReturn(Future.successful(Results.InternalServerError))

      implicit val request: FakeRequest[AnyContentAsJson] =
        fakeRequest(POST, routes.BulkEmailRemovalController.retrieveEmailRecord().url)
          .withJsonBody(Json.toJson(fraudEmailPayload))

      val result: Future[Result] = route(application, request).value
      status(result) mustBe INTERNAL_SERVER_ERROR
    }
  }

  "createEmailRecord POST /entity-resolver/bulk-email-removal/create " should {

    "return BAD_REQUEST when the request payload is invalid" in new TestCase {
      implicit val request: FakeRequest[AnyContentAsJson] =
        fakeRequest(POST, routes.BulkEmailRemovalController.createEmailRecord().url)
          .withJsonBody(Json.toJson(fraudEmailPayload))

      val result: Future[Result] = route(application, request).value
      status(result) mustBe BAD_REQUEST
    }

    "return OK when record is successfully created" in new TestCase {
      when(mockService.createEmailRecord(any())).thenReturn(Future.successful(Results.Ok))

      implicit val request: FakeRequest[AnyContentAsJson] =
        fakeRequest(POST, routes.BulkEmailRemovalController.createEmailRecord().url)
          .withJsonBody(Json.toJson(bulkEmailRemoval))

      val result: Future[Result] = route(application, request).value
      status(result) mustBe OK
    }

    "return INTERNAL_SERVER_ERROR when error occurred while inserting the record" in new TestCase {
      when(mockService.createEmailRecord(any())).thenReturn(Future.successful(Results.InternalServerError))

      implicit val request: FakeRequest[AnyContentAsJson] =
        fakeRequest(POST, routes.BulkEmailRemovalController.createEmailRecord().url)
          .withJsonBody(Json.toJson(bulkEmailRemoval))

      val result: Future[Result] = route(application, request).value
      status(result) mustBe INTERNAL_SERVER_ERROR
    }
  }

  "updateEmailRecordStatus POST /entity-resolver/bulk-email-removal/update " should {

    "return BAD_REQUEST when the request payload is invalid" in new TestCase {
      implicit val request: FakeRequest[AnyContentAsJson] =
        fakeRequest(POST, routes.BulkEmailRemovalController.updateEmailRecordStatus().url)
          .withJsonBody(Json.toJson(fraudEmailPayload))

      val result: Future[Result] = route(application, request).value
      status(result) mustBe BAD_REQUEST
    }

    "return OK when record is successfully created" in new TestCase {
      when(mockService.updateEmailRecordStatus(any())).thenReturn(Future.successful(Results.Ok))

      implicit val request: FakeRequest[AnyContentAsJson] =
        fakeRequest(POST, routes.BulkEmailRemovalController.updateEmailRecordStatus().url)
          .withJsonBody(Json.toJson(emailPayloadStatus))

      val result: Future[Result] = route(application, request).value
      status(result) mustBe OK
    }

    "return NOT_FOUND when record is not found for the provided details" in new TestCase {
      when(mockService.updateEmailRecordStatus(any())).thenReturn(Future.successful(Results.NotFound))

      implicit val request: FakeRequest[AnyContentAsJson] =
        fakeRequest(POST, routes.BulkEmailRemovalController.updateEmailRecordStatus().url)
          .withJsonBody(Json.toJson(emailPayloadStatus))

      val result: Future[Result] = route(application, request).value
      status(result) mustBe NOT_FOUND
    }

    "return INTERNAL_SERVER_ERROR when error occurred while inserting the record" in new TestCase {
      when(mockService.updateEmailRecordStatus(any())).thenReturn(Future.successful(Results.InternalServerError))

      implicit val request: FakeRequest[AnyContentAsJson] =
        fakeRequest(POST, routes.BulkEmailRemovalController.updateEmailRecordStatus().url)
          .withJsonBody(Json.toJson(emailPayloadStatus))

      val result: Future[Result] = route(application, request).value
      status(result) mustBe INTERNAL_SERVER_ERROR
    }
  }

  trait TestCase {
    val emptyString = ""

    val bulkEmailRemoval: BulkEmailRemoval =
      BulkEmailRemoval(
        _id = new ObjectId(),
        nino = TEST_NINO_STRING,
        sautr = TEST_SAUTR_STRING,
        emailId = TEST_EMAIL,
        status = NotStarted,
        uploadedUserId = TEST_EMAIL,
        dateUploaded = Instant.now()
      )

    val fraudEmailPayload = FraudEmailPayload(nino = TEST_NINO_STRING, sautr = TEST_SAUTR_STRING, email = TEST_EMAIL)
    val emailPayloadStatus = FraudEmailPayloadStatus(NotStarted, Some(TEST_REASON), fraudEmailPayload)

    val mockService: BulkEmailRemovalService = mock[BulkEmailRemovalService]

    val application: Application = new GuiceApplicationBuilder()
      .overrides(bind[BulkEmailRemovalService].toInstance(mockService))
      .configure("metrics.enabled" -> "false")
      .build()

    val controller: BulkEmailRemovalController = application.injector.instanceOf[BulkEmailRemovalController]

    def fakeRequest(method: String = emptyString, path: String = emptyString): FakeRequest[AnyContentAsEmpty.type] =
      FakeRequest(method, path)
        .asInstanceOf[FakeRequest[AnyContentAsEmpty.type]]
        .withHeaders(newHeaders = "X-Session-Id" -> "someSessionId")
  }
}
