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

import play.api.libs.json.{ Format, JsPath, Json, Reads }
import play.api.libs.functional.syntax._

case class PreferenceResponse(
  email: Option[EmailPreference],
  digital: Boolean
) {
  def isDigitalStatus: Boolean = {
    val isEmailVerified = email.map(_.isVerified).exists(identity)
    val hasBounces = email.map(_.hasBounces).exists(identity)
    digital && isEmailVerified && !hasBounces
  }
}

object PreferenceResponse {
  implicit val reads: Reads[PreferenceResponse] = Json.reads[PreferenceResponse]
}

case class EmailPreference(
  isVerified: Boolean,
  hasBounces: Boolean,
  email: Option[String] = None,
  pendingEmail: Option[String] = None
)

object EmailPreference {
  implicit val emailPrefReads: Reads[EmailPreference] = (
    (JsPath \ "isVerified").readNullable[Boolean] and
      (JsPath \ "hasBounces").readNullable[Boolean] and
      (JsPath \ "email").readNullable[String] and
      (JsPath \ "pendingEmail").readNullable[String]
  )((isVerified, hasBounces, email, pendingEmail) =>
    EmailPreference(isVerified.getOrElse(false), hasBounces.getOrElse(false), email, pendingEmail)
  )
}
