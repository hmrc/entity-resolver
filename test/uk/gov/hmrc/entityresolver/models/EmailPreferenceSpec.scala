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

import org.scalatestplus.play.PlaySpec
import play.api.libs.json.*

class EmailPreferenceSpec extends PlaySpec {

  "EmailPreference" should {

    "deserialize valid JSON correctly" when {
      "all the fields are present" in new TestCase {
        val result: EmailPreference = Json.parse(emailPreferenceJsonString).as[EmailPreference]
        result mustBe emailPreferenceOb
      }

      "email and pendingEmail are not present" in new TestCase {
        val result: EmailPreference = Json.parse(emailPreferenceWithOutEmailsJsonString).as[EmailPreference]
        result mustBe emailPreferenceOb.copy(email = None, pendingEmail = None)
      }
    }

    "fail deserialization with invalid json" in new TestCase {
      val json: JsValue = Json.parse(emailPreferenceInvalidJsonString)

      val result: JsResult[EmailPreference] = json.validate[EmailPreference]

      result.isError mustBe true
    }
  }

  trait TestCase {
    val email = "test@test.com"
    val pendingEmail = "test1@test.com"

    val emailPreferenceJsonString: String =
      """{
        |"isVerified":true,
        |"hasBounces":false,
        |"email":"test@test.com",
        |"pendingEmail":"test1@test.com"
        |}""".stripMargin

    val emailPreferenceWithOutEmailsJsonString: String =
      """{
        |"isVerified":true,
        |"hasBounces":false
        |}""".stripMargin

    val emailPreferenceInvalidJsonString: String = """{"hasBounces":"false"}""".stripMargin

    val emailPreferenceOb =
      EmailPreference(isVerified = true, hasBounces = false, email = Some(email), pendingEmail = Some(pendingEmail))
  }
}
