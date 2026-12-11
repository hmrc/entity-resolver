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

package uk.gov.hmrc.entityresolver.services

import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.*
import org.scalatest.concurrent.ScalaFutures
import org.scalatestplus.mockito.MockitoSugar
import org.scalatestplus.play.PlaySpec
import org.scalatestplus.play.guice.GuiceOneAppPerTest
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.libs.json.JsValue
import play.api.mvc.{ Request, * }
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.domain.{ Nino, SaUtr }
import uk.gov.hmrc.entityresolver.connectors.PreferencesConnector
import uk.gov.hmrc.entityresolver.models.{ Entity, EntityId, PreferenceStatus }
import uk.gov.hmrc.http.*
import uk.gov.hmrc.play.audit.http.connector.{ AuditConnector, AuditResult }
import uk.gov.hmrc.play.audit.model.DataEvent
import uk.gov.hmrc.entityresolver.TestData.{ TEST_EMAIL, TEST_EMAIL_OTHER }

import scala.concurrent.{ ExecutionContext, Future }

class ManualOptOutServiceSpec extends PlaySpec with ScalaFutures with MockitoSugar {

  "optOut" must {
    "return OK when get preferences returns opted-in for Generic and TaxCredits Unknown then opt out the user" in new TestCase {
      when(mockPreferencesConnector.getPreferencesForOptOut(entityId))
        .thenReturn(Future.successful(Some(PreferenceStatus(maybeGeneric = Some(true), maybeTaxCredits = None))))

      when(mockPreferencesConnector.optOutTerms(entityId, "generic", None))
        .thenReturn(Future.successful(true))

      manualOptOutService.optOut(entity).futureValue mustBe Results.Ok
    }

    "return Conflict when get preferences returns opted-out from Generic and TaxCredits Unknown then it should return conflicted" in new TestCase {
      when(mockPreferencesConnector.getPreferencesForOptOut(entityId))
        .thenReturn(Future.successful(Some(PreferenceStatus(maybeGeneric = Some(false), maybeTaxCredits = None))))

      manualOptOutService.optOut(entity).futureValue mustBe Results.Conflict

    }

    "return OK when get preferences returns opted-in for TaxCredits and Generic then opt out the user" in new TestCase {
      when(mockPreferencesConnector.getPreferencesForOptOut(entityId))
        .thenReturn(Future.successful(Some(PreferenceStatus(maybeGeneric = Some(true), maybeTaxCredits = Some(true)))))

      when(mockPreferencesConnector.optOutTerms(entityId, "generic", None))
        .thenReturn(Future.successful(true))

      when(mockPreferencesConnector.optOutTerms(entityId, "taxCredits", None))
        .thenReturn(Future.successful(true))

      manualOptOutService.optOut(entity).futureValue mustBe Results.Ok

    }

    "return OK when get preferences returns opted-in for Generic only then opt out the user" in new TestCase {
      when(mockPreferencesConnector.getPreferencesForOptOut(entityId))
        .thenReturn(Future.successful(Some(PreferenceStatus(maybeGeneric = Some(true), maybeTaxCredits = Some(false)))))

      when(mockPreferencesConnector.optOutTerms(entityId, "generic", None))
        .thenReturn(Future.successful(true))

      manualOptOutService.optOut(entity).futureValue mustBe Results.Ok
    }

    "return OK when get preferences returns opted-in for TaxCredits only then opt out the user" in new TestCase {
      when(mockPreferencesConnector.getPreferencesForOptOut(entityId))
        .thenReturn(Future.successful(Some(PreferenceStatus(maybeGeneric = Some(false), maybeTaxCredits = Some(true)))))

      when(mockPreferencesConnector.optOutTerms(entityId, "taxCredits", None))
        .thenReturn(Future.successful(true))

      manualOptOutService.optOut(entity).futureValue mustBe Results.Ok
    }

    "return NOT_FOUND when get preferences returns not found" in new TestCase {
      when(mockPreferencesConnector.getPreferencesForOptOut(entityId))
        .thenReturn(Future.successful(None))

      manualOptOutService.optOut(entity).futureValue mustBe Results.NotFound
    }

    "return CONFLICT when get preferences returns opted-out for both" in new TestCase {
      when(mockPreferencesConnector.getPreferencesForOptOut(entityId))
        .thenReturn(
          Future.successful(Some(PreferenceStatus(maybeGeneric = Some(false), maybeTaxCredits = Some(false))))
        )

      manualOptOutService.optOut(entity).futureValue mustBe Results.Conflict
    }

    "return INTERNAL_SERVER_ERROR when get preferences fails" in new TestCase {
      when(mockPreferencesConnector.getPreferencesForOptOut(entityId))
        .thenReturn(
          Future.failed(new InternalServerException("Preference not found"))
        )

      manualOptOutService.optOut(entity).futureValue mustBe Results.InternalServerError
    }

    "return INTERNAL_SERVER_ERROR when get preferences returns opted-in then opt out fails" in new TestCase {
      when(mockPreferencesConnector.getPreferencesForOptOut(entityId))
        .thenReturn(
          Future.successful(Some(PreferenceStatus(maybeGeneric = Some(true), maybeTaxCredits = Some(true))))
        )

      when(mockPreferencesConnector.optOutTerms(entityId, "generic"))
        .thenReturn(Future.failed(new RuntimeException("error")))

      manualOptOutService.optOut(entity).futureValue mustBe Results.InternalServerError

    }

  }

  "fraudEmailOptOut" must {
    "return OK when get preferences found for entityId and email," +
      " returns opted-in for Generic and TaxCredits Unknown then opt out the user" in new TestCase {
        when(mockPreferencesConnector.getPreferencesForOptOut(entityId, Some(email)))
          .thenReturn(Future.successful(Some(PreferenceStatus(maybeGeneric = Some(true), maybeTaxCredits = None))))

        when(mockPreferencesConnector.optOutTerms(entityId, "generic", Some(email)))
          .thenReturn(Future.successful(true))

        val result: Future[Result] = manualOptOutService.fraudEmailOptOut(entity, email)
        status(result) mustBe OK
      }

    "return Conflict when get preferences found for entityId and email, returns opted-out from Generic and" +
      " TaxCredits Unknown then it should return conflicted" in new TestCase {
        when(mockPreferencesConnector.getPreferencesForOptOut(entityId, Some(email)))
          .thenReturn(Future.successful(Some(PreferenceStatus(maybeGeneric = Some(false), maybeTaxCredits = None))))

        val result: Future[Result] = manualOptOutService.fraudEmailOptOut(entity, email)

        status(result) mustBe CONFLICT
      }

    "return NOT_FOUND when get preferences returns not found for the entityId with matched email" in new TestCase {
      when(mockPreferencesConnector.getPreferencesForOptOut(entityId, Some(email)))
        .thenReturn(Future.successful(None))

      val result: Future[Result] = manualOptOutService.fraudEmailOptOut(entity, email)

      status(result) mustBe NOT_FOUND
    }

    "return NOT_FOUND when get preferences found for the entityId but with different email" in new TestCase {
      when(mockPreferencesConnector.getPreferencesForOptOut(entityId, Some(email)))
        .thenReturn(Future.successful(None))

      val result: Future[Result] = manualOptOutService.fraudEmailOptOut(entity, email)

      status(result) mustBe NOT_FOUND
    }

    "return INTERNAL_SERVER_ERROR when error occurs while calling preferences endpoint" in new TestCase {}

  }

  "audit" must {
    "log the audit details correctly" when {

      "audit TxSucceeded for UTR" in new AuditTestCase {
        await(manualOptOutService.audit(wasSuccessful = true, Set(utr), "Opted out"))

        dataEventCaptor.getValue must have(
          Symbol("auditSource")("entity-resolver"),
          Symbol("auditType")("TxSucceeded"),
          Symbol("tags")(
            Map(
              "transactionName" -> "Manual Opt-Out: Opted out"
            )
          ),
          Symbol("detail")(
            Map(
              "sautr" -> utr.value
            )
          )
        )
      }

      "audit TxSucceeded for with NINO and UTR" in new AuditTestCase {
        await(manualOptOutService.audit(wasSuccessful = true, Set(nino, utr), "Opted out"))

        dataEventCaptor.getValue must have(
          Symbol("auditSource")("entity-resolver"),
          Symbol("auditType")("TxSucceeded"),
          Symbol("tags")(
            Map(
              "transactionName" -> "Manual Opt-Out: Opted out"
            )
          ),
          Symbol("detail")(
            Map(
              "nino"  -> nino.value,
              "sautr" -> utr.value
            )
          )
        )
      }

      "audit TxSucceeded for UTR when email is present" in new AuditTestCase {
        await(manualOptOutService.audit(wasSuccessful = true, Set(utr), "Opted out", Some(TEST_EMAIL)))

        dataEventCaptor.getValue must have(
          Symbol("auditSource")("entity-resolver"),
          Symbol("auditType")("TxSucceeded"),
          Symbol("tags")(
            Map(
              "transactionName" -> "Fraud Email Manual Opt-Out: Opted out"
            )
          ),
          Symbol("detail")(
            Map(
              "sautr" -> utr.value,
              "email" -> TEST_EMAIL
            )
          )
        )
      }

      "audit TxSucceeded for NINO" in new AuditTestCase {
        await(manualOptOutService.audit(wasSuccessful = true, Set(nino), "Opted out"))

        dataEventCaptor.getValue must have(
          Symbol("auditSource")("entity-resolver"),
          Symbol("auditType")("TxSucceeded"),
          Symbol("tags")(
            Map(
              "transactionName" -> "Manual Opt-Out: Opted out"
            )
          ),
          Symbol("detail")(
            Map(
              "nino" -> nino.value
            )
          )
        )
      }

      "audit TxSucceeded for NINO when email is present" in new AuditTestCase {
        await(manualOptOutService.audit(wasSuccessful = true, Set(nino), "Opted out", Some(TEST_EMAIL)))

        dataEventCaptor.getValue must have(
          Symbol("auditSource")("entity-resolver"),
          Symbol("auditType")("TxSucceeded"),
          Symbol("tags")(
            Map(
              "transactionName" -> "Fraud Email Manual Opt-Out: Opted out"
            )
          ),
          Symbol("detail")(
            Map(
              "nino"  -> nino.value,
              "email" -> TEST_EMAIL
            )
          )
        )
      }

      "audit TxSucceeded for NINO and UTR when email is present" in new AuditTestCase {
        await(manualOptOutService.audit(wasSuccessful = true, Set(nino, utr), "Opted out", Some(TEST_EMAIL)))

        dataEventCaptor.getValue must have(
          Symbol("auditSource")("entity-resolver"),
          Symbol("auditType")("TxSucceeded"),
          Symbol("tags")(
            Map(
              "transactionName" -> "Fraud Email Manual Opt-Out: Opted out"
            )
          ),
          Symbol("detail")(
            Map(
              "nino"  -> nino.value,
              "sautr" -> utr.value,
              "email" -> TEST_EMAIL
            )
          )
        )
      }

      "audit UTR Failed if failed to opt out" in new AuditTestCase {
        await(manualOptOutService.audit(wasSuccessful = false, Set(utr), "No preference"))

        dataEventCaptor.getValue must have(
          Symbol("auditSource")("entity-resolver"),
          Symbol("auditType")("TxFailed"),
          Symbol("tags")(
            Map(
              "transactionName" -> "Manual Opt-Out: No preference"
            )
          ),
          Symbol("detail")(
            Map(
              "sautr" -> utr.value
            )
          )
        )
      }

      "audit UTR Failed if failed to opt out when email is present" in new AuditTestCase {
        await(manualOptOutService.audit(wasSuccessful = false, Set(utr), "No preference", Some(TEST_EMAIL)))

        dataEventCaptor.getValue must have(
          Symbol("auditSource")("entity-resolver"),
          Symbol("auditType")("TxFailed"),
          Symbol("tags")(
            Map(
              "transactionName" -> "Fraud Email Manual Opt-Out: No preference"
            )
          ),
          Symbol("detail")(
            Map(
              "sautr" -> utr.value,
              "email" -> TEST_EMAIL
            )
          )
        )
      }

      "audit NINO Failed if failed to opt out" in new AuditTestCase {
        await(manualOptOutService.audit(wasSuccessful = false, Set(nino), "No preference"))

        dataEventCaptor.getValue must have(
          Symbol("auditSource")("entity-resolver"),
          Symbol("auditType")("TxFailed"),
          Symbol("tags")(
            Map(
              "transactionName" -> "Manual Opt-Out: No preference"
            )
          ),
          Symbol("detail")(
            Map(
              "nino" -> nino.value
            )
          )
        )
      }

      "audit NINO Failed if failed to opt out when email is present" in new AuditTestCase {
        await(manualOptOutService.audit(wasSuccessful = false, Set(nino), "No preference", Some(TEST_EMAIL)))

        dataEventCaptor.getValue must have(
          Symbol("auditSource")("entity-resolver"),
          Symbol("auditType")("TxFailed"),
          Symbol("tags")(
            Map(
              "transactionName" -> "Fraud Email Manual Opt-Out: No preference"
            )
          ),
          Symbol("detail")(
            Map(
              "nino"  -> nino.value,
              "email" -> TEST_EMAIL
            )
          )
        )
      }

      "audit NINO and UTR Failed if failed to opt out when email is present" in new AuditTestCase {
        await(manualOptOutService.audit(wasSuccessful = false, Set(nino, utr), "No preference", Some(TEST_EMAIL)))

        dataEventCaptor.getValue must have(
          Symbol("auditSource")("entity-resolver"),
          Symbol("auditType")("TxFailed"),
          Symbol("tags")(
            Map(
              "transactionName" -> "Fraud Email Manual Opt-Out: No preference"
            )
          ),
          Symbol("detail")(
            Map(
              "nino"  -> nino.value,
              "sautr" -> utr.value,
              "email" -> TEST_EMAIL
            )
          )
        )
      }
    }
  }

  trait AuditTestCase extends TestCase {
    val dataEventCaptor: ArgumentCaptor[DataEvent] = ArgumentCaptor.forClass(classOf[DataEvent])
    when(mockAuditConnector.sendEvent(dataEventCaptor.capture())(any[HeaderCarrier], any[ExecutionContext]))
      .thenReturn(Future.successful(AuditResult.Success))
  }

  trait TestCase {
    val email = "test@test.com"

    val entityId = EntityId("1234")
    val utr: SaUtr = SaUtr("5678")
    val nino = Nino("CE043355D")
    val entity = Entity(entityId, utr)

    implicit val hc: HeaderCarrier = HeaderCarrier()
    implicit val request: Request[AnyContent] = FakeRequest()

    val mockPreferencesConnector: PreferencesConnector = mock[PreferencesConnector]
    val mockAuditConnector: AuditConnector = mock[AuditConnector]

    val application: Application = new GuiceApplicationBuilder()
      .overrides(bind[PreferencesConnector].toInstance(mockPreferencesConnector))
      .overrides(bind[AuditConnector].toInstance(mockAuditConnector))
      .configure("appName" -> "entity-resolver")
      .configure("metrics.enabled" -> "false")
      .build()

    val manualOptOutService: ManualOptOutService = application.injector.instanceOf[ManualOptOutService]
  }

}
