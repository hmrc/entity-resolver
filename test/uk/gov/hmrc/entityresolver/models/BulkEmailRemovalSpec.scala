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
import play.api.libs.json.{ JsNumber, JsResultException, JsString, Json }
import uk.gov.hmrc.entityresolver.SpecBase
import uk.gov.hmrc.entityresolver.instantNow

import java.time.Instant

class BulkEmailRemovalSpec extends SpecBase {
  "bulkEmailRemovalFormat" should {
    import BulkEmailRemoval.bulkEmailRemovalFormat

    "read the valid json" in new TestCase {
      Json.parse(bulkEmailRemovalJsonString).as[BulkEmailRemoval] mustBe bulkEmailRemOb
    }

    "throw the exception for invalid status" in new TestCase {
      intercept[JsResultException] {
        Json.parse(bulkEmailRemovalInvalidJsonString).as[BulkEmailRemoval]
      }
    }

    "write the correct object" in new TestCase {
      Json.toJson(bulkEmailRemOb) mustBe Json.parse(bulkEmailRemovalJsonString)
    }
  }

  trait TestCase {
    val ninoString = "NA000914D"
    val saUtrString = "9876543210"
    val email = "test@test.com"
    val dateUploaded: Instant = instantNow()

    val bulkEmailRemOb = BulkEmailRemoval(
      nino = ninoString,
      sautr = saUtrString,
      emailId = email,
      uploadedUserId = email,
      dateUploaded = dateUploaded
    )

    val bulkEmailRemovalJsonString: String =
      s"""{
         |"nino":"NA000914D",
         |"sautr":"9876543210",
         |"emailId":"test@test.com",
         |"uploadedUserId":"test@test.com",
         |"dateUploaded":"${dateUploaded.toString}"
         |}""".stripMargin

    val bulkEmailRemovalInvalidJsonString: String =
      """{
        |"sautr":"9876543210",
        |"emailId":"test@test.com",
        |"uploadedUserId":"test@test.com",
        |"dateUploaded":"2026-12-30T13:30:40.404Z"
        |}""".stripMargin
  }
}
