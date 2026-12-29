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

package uk.gov.hmrc.entityresolver.models

import org.scalatest.matchers.must.Matchers.mustBe
import uk.gov.hmrc.entityresolver.SpecBase
import play.api.libs.json.*
import uk.gov.hmrc.entityresolver.TestData.TEST_REASON
import uk.gov.hmrc.entityresolver.models.EmailRemovalStatus.NotStarted

class FraudEmailPayloadSpec extends SpecBase {

  "FraudEmailPayload.fraudEmailFormats" should {
    "read the json correctly" in new TestCase {
      Json.parse(jsonString).as[FraudEmailPayload] mustBe fraudEmailPayload
    }

    "write the object correctly" in new TestCase {
      Json.toJson(fraudEmailPayload) mustBe Json.parse(jsonString)
    }

    "throw exception for invalid json" in new TestCase {
      intercept[JsResultException] {
        Json.parse(invalidJsonString).as[FraudEmailPayload]
      }
    }
  }

  "FraudEmailPayloadStatus.fraudEmailStatusFormats" should {
    "read the json correctly" in new TestCase {
      Json.parse(fraudEmailStatusJsonString).as[FraudEmailPayloadStatus] mustBe fraudEmailPayloadStatus
      Json.parse(fraudEmailStatusJsonString1).as[FraudEmailPayloadStatus] mustBe fraudEmailPayloadStatus.copy(reason =
        None
      )
    }

    "write the object correctly" in new TestCase {
      Json.toJson(fraudEmailPayloadStatus) mustBe Json.parse(fraudEmailStatusJsonString)
    }

    "throw exception for invalid json" in new TestCase {
      intercept[JsResultException] {
        Json.parse(fraudEmailStatusInvalidJsonString).as[FraudEmailPayloadStatus]
      }
    }
  }

  trait TestCase {
    val jsonString: String = """{"nino":"AB112233A","sautr":"1234567890","email":"test@test.com"}"""
    val fraudEmailStatusJsonString: String =
      """{"status":"NOT_STARTED","reason":"Preference not found","fraudEmailPayload":{"nino":"AB112233A","sautr":"1234567890","email":"test@test.com"}}"""

    val fraudEmailStatusJsonString1: String =
      """{"status":"NOT_STARTED","fraudEmailPayload":{"nino":"AB112233A","sautr":"1234567890","email":"test@test.com"}}"""

    val invalidJsonString = """{"nino":"AB112233A","saUtr":"1234567890","email":"test@test.com"}"""
    val fraudEmailStatusInvalidJsonString =
      """{"status":"UNKNOWN","reason":"Preference not found","fraudEmailPayload":{"nino":"AB112233A","sautr":"1234567890","email":"test@test.com"}}"""

    val fraudEmailPayload = FraudEmailPayload("AB112233A", "1234567890", "test@test.com")
    val fraudEmailPayloadStatus = FraudEmailPayloadStatus(NotStarted, Some(TEST_REASON), fraudEmailPayload)
  }
}
