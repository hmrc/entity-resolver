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
import uk.gov.hmrc.entityresolver.models.EmailRemovalStatus.*

class BulkEmailRemovalSpec extends SpecBase {

  "EmailRemovalStatus.fromString" should {
    "correct status for valid values" in {
      EmailRemovalStatus.fromString("NOT_STARTED") mustBe Some(NotStarted)
      EmailRemovalStatus.fromString("IN_PROGRESS") mustBe Some(InProgress)
      EmailRemovalStatus.fromString("SUCCESS") mustBe Some(Success)
      EmailRemovalStatus.fromString("FAILED") mustBe Some(Failed)
      EmailRemovalStatus.fromString("COMPLETE") mustBe Some(Complete)
    }

    "return None for invalid values" in {
      EmailRemovalStatus.fromString("unknown") mustBe empty
    }
  }

  "EmailRemovalStatus.format" should {
    import EmailRemovalStatus.emailRemovalStatusFormat

    "read the valid status" in {
      JsString("NOT_STARTED").as[EmailRemovalStatus] mustBe NotStarted
      JsString("IN_PROGRESS").as[EmailRemovalStatus] mustBe InProgress
      JsString("SUCCESS").as[EmailRemovalStatus] mustBe Success
      JsString("FAILED").as[EmailRemovalStatus] mustBe Failed
      JsString("COMPLETE").as[EmailRemovalStatus] mustBe Complete
    }

    "throw the exception for invalid status" in {
      intercept[JsResultException] {
        JsString("UNKNOWN").as[EmailRemovalStatus]
      }.errors.map { x =>
        x._2.head.message mustBe "Unknown emailRemoval status: UNKNOWN"
      }

      intercept[JsResultException] {
        JsNumber(BigDecimal(1)).as[EmailRemovalStatus]
      }
    }

    "write the correct status" in {
      Json.toJson(NotStarted) mustBe JsString("NOT_STARTED")
      Json.toJson(InProgress) mustBe JsString("IN_PROGRESS")
      Json.toJson(Success) mustBe JsString("SUCCESS")
      Json.toJson(Failed) mustBe JsString("FAILED")
      Json.toJson(Complete) mustBe JsString("COMPLETE")
    }
  }
}
