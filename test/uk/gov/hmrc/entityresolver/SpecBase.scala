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

package uk.gov.hmrc.entityresolver

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import org.scalatestplus.play.guice.GuiceOneAppPerSuite
import play.api.Application
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.mvc.AnyContentAsEmpty
import play.api.test.FakeRequest

trait SpecBase extends AnyWordSpec with GuiceOneAppPerSuite with Matchers {
  val emptyString = ""

  implicit val request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(emptyString, emptyString)
    .asInstanceOf[FakeRequest[AnyContentAsEmpty.type]]
    .withHeaders(newHeaders = "X-Session-Id" -> "someSessionId")

  def fakeRequest(method: String = emptyString, path: String = emptyString): FakeRequest[AnyContentAsEmpty.type] =
    FakeRequest(method, path)
      .asInstanceOf[FakeRequest[AnyContentAsEmpty.type]]
      .withHeaders(newHeaders = "X-Session-Id" -> "someSessionId")

  lazy val application: Application = new GuiceApplicationBuilder()
    .configure("metrics.enabled" -> false)
    .configure("auditing.enabled" -> false)
    .configure("metrics.graphite.enabled" -> false)
    .build()
}
