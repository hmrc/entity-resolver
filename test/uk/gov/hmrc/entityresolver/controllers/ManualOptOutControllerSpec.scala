/*
 * Copyright 2023 HM Revenue & Customs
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

import org.apache.pekko.stream.Materializer
import org.mockito.ArgumentMatchers.{ any, anyBoolean, anyString }
import org.mockito.ArgumentMatchers.eq as argEq
import org.mockito.Mockito.{ times, verify, when }
import org.scalatest.concurrent.ScalaFutures
import org.scalatestplus.mockito.MockitoSugar
import org.scalatestplus.play.PlaySpec
import org.scalatestplus.play.guice.GuiceOneAppPerTest
import play.api.Application
import play.api.http.Status
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.inject.bind
import play.api.libs.json.{ JsObject, JsString, JsValue, Json }
import play.api.mvc.{ AnyContent, AnyContentAsEmpty, AnyContentAsFormUrlEncoded, AnyContentAsJson, Request, Result, Results }
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.domain.TaxIds.TaxIdWithName
import uk.gov.hmrc.domain.{ HmrcMtdItsa, Nino, SaUtr, SimpleName, TaxIdentifier }
import uk.gov.hmrc.entityresolver.models.{ Entity, EntityId, FraudEmailPayload }
import uk.gov.hmrc.entityresolver.repository.EntityRepository
import uk.gov.hmrc.entityresolver.services.ManualOptOutService
import uk.gov.hmrc.http.HeaderCarrier

import scala.concurrent.{ ExecutionContext, Future }

class ManualOptOutControllerSpec extends PlaySpec with MockitoSugar with ScalaFutures {

  "manualOptOut" should {

    "fail on an invalid Nino" in new TestCase {
      private val result = call(controller.manualOptOut(ninoRegime, "invalidnino"), FakeRequest())
      status(result) mustBe Status.INTERNAL_SERVER_ERROR
    }

    "return OK and audit as succeeded with manual opt out for a saUtr if entityId is present, opted in and call to opt out successful" in new TestCase {
      when(mockEntityRepo.findBy(argEq(utr))(any[ExecutionContext])).thenReturn(Future.successful(Some(entityWithUtr)))
      when(mockService.optOut(argEq(entityWithUtr))(any[HeaderCarrier], any[Request[AnyContent]]))
        .thenReturn(Future.successful(Results.Ok))

      private val result = call(controller.manualOptOut(saUtrRegime, utrId), FakeRequest())
      status(result) mustBe Status.OK

      verify(mockService, times(1)).audit(argEq(true), argEq(Set(utr)), argEq("Opted out"), argEq(None))(
        any[HeaderCarrier]
      )
    }

    "return OK and audit as succeeded with manual opt out for a nino if entityId is present, opted in and call to opt out successful" in new TestCase {
      when(mockEntityRepo.findBy(argEq(nino))(any[ExecutionContext]))
        .thenReturn(Future.successful(Some(entityWithNino)))
      when(mockService.optOut(argEq(entityWithNino))(any[HeaderCarrier], any[Request[AnyContent]]))
        .thenReturn(Future.successful(Results.Ok))

      private val result = call(controller.manualOptOut(ninoRegime, ninoId), FakeRequest())
      status(result) mustBe Status.OK

      verify(mockService, times(1)).audit(argEq(true), argEq(Set(nino)), argEq("Opted out"), argEq(None))(
        any[HeaderCarrier]
      )
    }

    "return OK and audit as succeeded with manual opt out for a itsa if entityId is present, opted in and call to opt out successful" in new TestCase {
      when(mockEntityRepo.findBy(argEq(itsa))(any[ExecutionContext]))
        .thenReturn(Future.successful(Some(entityWithItsa)))
      when(mockService.optOut(argEq(entityWithItsa))(any[HeaderCarrier], any[Request[AnyContent]]))
        .thenReturn(Future.successful(Results.Ok))

      private val result = call(controller.manualOptOut(itsaRegime, itsaId), FakeRequest())
      status(result) mustBe Status.OK

      verify(mockService, times(1)).audit(argEq(true), argEq(Set(itsa)), argEq("Opted out"), argEq(None))(
        any[HeaderCarrier]
      )
    }

    "return CONFLICT and audit as succeeded with already opted out if entityId is present but preference already opted out" in new TestCase {
      when(mockEntityRepo.findBy(argEq(utr))(any[ExecutionContext])).thenReturn(Future.successful(Some(entityWithUtr)))
      when(mockService.optOut(argEq(entityWithUtr))(any[HeaderCarrier], any[Request[AnyContent]]))
        .thenReturn(Future.successful(Results.Conflict))

      private val result = call(controller.manualOptOut(saUtrRegime, utrId), FakeRequest())
      status(result) mustBe Status.CONFLICT

      verify(mockService, times(1)).audit(argEq(true), argEq(Set(utr)), argEq("Already opted out"), argEq(None))(
        any[HeaderCarrier]
      )
      verify(mockService, times(1)).optOut(argEq(entityWithUtr))(any[HeaderCarrier], any[Request[AnyContent]])
    }

    "return NOT_FOUND and audit as failed with No Preference if entityId is present but no matching preference" in new TestCase {
      when(mockEntityRepo.findBy(argEq(utr))(any[ExecutionContext])).thenReturn(Future.successful(Some(entityWithUtr)))
      when(mockService.optOut(argEq(entityWithUtr))(any[HeaderCarrier], any[Request[AnyContent]]))
        .thenReturn(Future.successful(Results.NotFound))

      private val result = call(controller.manualOptOut(saUtrRegime, utrId), FakeRequest())
      status(result) mustBe Status.NOT_FOUND

      verify(mockService, times(1)).audit(argEq(true), argEq(Set(utr)), argEq("No preference"), argEq(None))(
        any[HeaderCarrier]
      )
      verify(mockService, times(1)).optOut(argEq(entityWithUtr))(any[HeaderCarrier], any[Request[AnyContent]])
    }

    "return INTERNAL_SERVER_ERROR if entityId is present and call to connector fails" in new TestCase {
      when(mockEntityRepo.findBy(argEq(utr))(any[ExecutionContext])).thenReturn(Future.successful(Some(entityWithUtr)))
      when(mockService.optOut(argEq(entityWithUtr))(any[HeaderCarrier], any[Request[AnyContent]]))
        .thenReturn(Future.successful(Results.InternalServerError))

      private val result = call(controller.manualOptOut(saUtrRegime, utrId), FakeRequest())
      status(result) mustBe Status.INTERNAL_SERVER_ERROR

      verify(mockService, times(0)).audit(anyBoolean(), any[Set[TaxIdWithName]](), anyString(), argEq(None))(
        any[HeaderCarrier]
      )
    }

    "return PRECONDITION_FAILED and audit as failed with No EntityId if entityId is not found" in new TestCase {
      when(mockEntityRepo.findBy(argEq(utr))(any[ExecutionContext])).thenReturn(Future.successful(None))

      private val result = call(controller.manualOptOut(saUtrRegime, utrId), FakeRequest())
      status(result) mustBe Status.PRECONDITION_FAILED

      verify(mockService, times(1)).audit(argEq(false), argEq(Set(utr)), argEq("No EntityId"), argEq(None))(
        any[HeaderCarrier]
      )
      verify(mockService, times(0)).optOut(argEq(entityWithUtr))(any[HeaderCarrier], any[Request[AnyContent]])
    }

    "return NOT_FOUND without audit if regime not supported" in new TestCase {
      private val result = call(controller.manualOptOut("unknown-regime", "123456"), FakeRequest())
      status(result) mustBe Status.NOT_FOUND
      verify(mockService, times(0)).audit(anyBoolean(), any[Set[TaxIdWithName]](), anyString(), argEq(None))(
        any[HeaderCarrier]
      )
    }
  }

  "fraudEmailManualOptOut" should {
    "successfully process the valid json" in new TestCase {
      when(mockEntityRepo.findByAll(any[Set[TaxIdWithName]]())).thenReturn(Future.successful(Seq(entityWithNino)))
      when(
        mockService.fraudEmailOptOut(argEq(entityWithNino), argEq(testEmail))(any[HeaderCarrier])
      )
        .thenReturn(Future.successful(Results.Ok))

      implicit val request: FakeRequest[AnyContentAsJson] =
        fakeRequest(POST, routes.ManualOptOutController.fraudEmailManualOptOut().url)
          .withJsonBody(fraudEmailPayloadJson)

      val result: Future[Result] = route(application, request).value

      status(result) mustBe OK

      verify(mockService, times(1))
        .audit(argEq(true), argEq(Set(nino, SaUtr("123456789"))), argEq("Opted out"), argEq(Some(testEmail)))(
          any[HeaderCarrier]
        )
    }

    "throw exception for invalid json" in new TestCase {
      implicit val request: FakeRequest[AnyContentAsJson] =
        fakeRequest(POST, routes.ManualOptOutController.fraudEmailManualOptOut().url)
          .withJsonBody(fraudEmailInvalidPayloadJson)

      val result: Future[Result] = route(application, request).value

      status(result) mustBe INTERNAL_SERVER_ERROR

      verify(mockService, times(0)).audit(anyBoolean(), any[Set[TaxIdWithName]](), anyString(), any[Option[String]]())(
        any[HeaderCarrier]
      )
    }

    "return OK and audit as succeeded with fraud email manual opt out for fraud email payload," +
      " if only one entityId (for the fraud payload) is present, opted in and call to opt out successful" in new TestCase {

        when(mockEntityRepo.findByAll(any[Set[TaxIdWithName]]())).thenReturn(Future.successful(Seq(entityWithNino)))
        when(
          mockService
            .fraudEmailOptOut(argEq(entityWithNino), argEq(testEmail))(any[HeaderCarrier])
        )
          .thenReturn(Future.successful(Results.Ok))

        implicit val request: FakeRequest[AnyContentAsJson] =
          fakeRequest(POST, routes.ManualOptOutController.fraudEmailManualOptOut().url)
            .withJsonBody(fraudEmailPayloadJson)

        val result: Future[Result] = route(application, request).value

        status(result) mustBe OK

        verify(mockService, times(1))
          .audit(argEq(true), argEq(Set(nino, SaUtr("123456789"))), argEq("Opted out"), argEq(Some(testEmail)))(
            any[HeaderCarrier]
          )
      }

    "return NOT_IMPLEMENTED and audit as succeeded with fraud email manual opt out for fraud email payload," +
      " if multiple entityIds are present, opted in and call to opt out successful" in new TestCase {
        when(mockEntityRepo.findByAll(any[Set[TaxIdWithName]]()))
          .thenReturn(Future.successful(Seq(entityWithNino, entityWithUtr)))

        implicit val request: FakeRequest[AnyContentAsJson] =
          fakeRequest(POST, routes.ManualOptOutController.fraudEmailManualOptOut().url)
            .withJsonBody(fraudEmailPayloadJson)

        val result: Future[Result] = route(application, request).value

        status(result) mustBe NOT_IMPLEMENTED

        verify(mockService, times(0))
          .audit(anyBoolean(), any[Set[TaxIdWithName]](), anyString(), any[Option[String]]())(
            any[HeaderCarrier]
          )
      }

    "return CONFLICT and audit as succeeded with fraud email manual opt out for fraud email payload," +
      " if entityId is present but preference already opted out" in new TestCase {

        when(mockEntityRepo.findByAll(any[Set[TaxIdWithName]]())).thenReturn(Future.successful(Seq(entityWithNino)))
        when(
          mockService
            .fraudEmailOptOut(argEq(entityWithNino), argEq(testEmail))(any[HeaderCarrier])
        )
          .thenReturn(Future.successful(Results.Conflict))

        implicit val request: FakeRequest[AnyContentAsJson] =
          fakeRequest(POST, routes.ManualOptOutController.fraudEmailManualOptOut().url)
            .withJsonBody(fraudEmailPayloadJson)

        val result: Future[Result] = route(application, request).value

        status(result) mustBe CONFLICT

        verify(mockService, times(1))
          .audit(argEq(true), argEq(Set(nino, SaUtr("123456789"))), argEq("Already opted out"), argEq(Some(testEmail)))(
            any[HeaderCarrier]
          )
      }

    "return NOT_FOUND and audit as failed with No Preference for fraud email payload," +
      " if entityId is present but no matching preference" in new TestCase {
        when(mockEntityRepo.findByAll(any[Set[TaxIdWithName]]())).thenReturn(Future.successful(Seq(entityWithNino)))
        when(
          mockService
            .fraudEmailOptOut(argEq(entityWithNino), argEq(testEmail))(any[HeaderCarrier])
        )
          .thenReturn(Future.successful(Results.NotFound))

        implicit val request: FakeRequest[AnyContentAsJson] =
          fakeRequest(POST, routes.ManualOptOutController.fraudEmailManualOptOut().url)
            .withJsonBody(fraudEmailPayloadJson)

        val result: Future[Result] = route(application, request).value

        status(result) mustBe NOT_FOUND

        verify(mockService, times(1))
          .audit(argEq(true), argEq(Set(nino, SaUtr("123456789"))), argEq("No preference"), argEq(Some(testEmail)))(
            any[HeaderCarrier]
          )
      }

    "return INTERNAL_SERVER_ERROR if entityId is present and call to connector fails" in new TestCase {
      when(mockEntityRepo.findByAll(any[Set[TaxIdWithName]]())).thenReturn(Future.successful(Seq(entityWithNino)))
      when(
        mockService.fraudEmailOptOut(argEq(entityWithNino), argEq(testEmail))(any[HeaderCarrier])
      )
        .thenReturn(Future.successful(Results.InternalServerError))

      implicit val request: FakeRequest[AnyContentAsJson] =
        fakeRequest(POST, routes.ManualOptOutController.fraudEmailManualOptOut().url)
          .withJsonBody(fraudEmailPayloadJson)

      val result: Future[Result] = route(application, request).value

      status(result) mustBe INTERNAL_SERVER_ERROR
    }

    "return PRECONDITION_FAILED and audit as failed with No EntityId if entityId is not found" in new TestCase {
      when(mockEntityRepo.findByAll(any[Set[TaxIdWithName]]())).thenReturn(Future.successful(Seq()))

      implicit val request: FakeRequest[AnyContentAsJson] =
        fakeRequest(POST, routes.ManualOptOutController.fraudEmailManualOptOut().url)
          .withJsonBody(fraudEmailPayloadJson)

      val result: Future[Result] = route(application, request).value

      status(result) mustBe PRECONDITION_FAILED
    }
  }

  trait TestCase {
    val emptyString = ""

    val saUtrRegime = "sa"
    val ninoRegime = "paye"
    val itsaRegime = "itsa"

    val utrId = "1234"
    val sautr = "123456789"
    val ninoId = "CE043355D"
    val itsaId = "testItsa"
    val utr = SaUtr(utrId)
    val nino = Nino(ninoId)
    val itsa = HmrcMtdItsa(itsaId)

    val testEmail = "test@test.com"

    val validFraudEmailPayload = FraudEmailPayload(ninoId, sautr, testEmail)

    val entityWithUtr = Entity(EntityId("7654"), utr)
    val entityWithNino = Entity(EntityId("7600"), nino)
    val entityWithItsa = Entity(EntityId("7601"), itsa)

    val fraudEmailPayloadJson: JsObject =
      Json.obj("nino" -> JsString(ninoId), "sautr" -> JsString(sautr), "email" -> JsString(testEmail))

    val fraudEmailInvalidPayloadJson: JsObject = Json.obj("nino" -> "", "sautr" -> "", "email" -> JsString(testEmail))

    val mockEntityRepo: EntityRepository = mock[EntityRepository]
    val mockService: ManualOptOutService = mock[ManualOptOutService]

    val application: Application = new GuiceApplicationBuilder()
      .overrides(bind[EntityRepository].toInstance(mockEntityRepo))
      .overrides(bind[ManualOptOutService].toInstance(mockService))
      .configure("metrics.enabled" -> "false")
      .build()

    val controller: ManualOptOutController = application.injector.instanceOf[ManualOptOutController]

    implicit val mat: Materializer = application.injector.instanceOf[Materializer]

    def fakeRequest(method: String = emptyString, path: String = emptyString): FakeRequest[AnyContentAsEmpty.type] =
      FakeRequest(method, path)
        .asInstanceOf[FakeRequest[AnyContentAsEmpty.type]]
        .withHeaders(newHeaders = "X-Session-Id" -> "someSessionId")
  }

}
