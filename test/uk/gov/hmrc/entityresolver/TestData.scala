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

package uk.gov.hmrc.entityresolver

import uk.gov.hmrc.domain.{ Nino, SaUtr }
import utils.Generate

object TestData {

  val TEST_EMAIL = "test@test.com"
  val TEST_EMAIL_OTHER = "other@test.com"

  val TEST_NINO_STRING = "AB112233A"
  val TEST_NINO: Nino = Nino(TEST_NINO_STRING)

  val TEST_UTR_STRING = "9876543210"
  val TEST_UTR: SaUtr = SaUtr(TEST_UTR_STRING)

  val TEST_REASON = "Preference not found"
}
