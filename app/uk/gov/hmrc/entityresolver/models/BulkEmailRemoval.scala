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

import org.mongodb.scala.bson.ObjectId
import play.api.libs.json.{ Format, JsError, JsResult, JsString, JsSuccess, Json, OFormat, Reads, Writes }
import uk.gov.hmrc.entityresolver.instantNow
import uk.gov.hmrc.mongo.play.json.formats.MongoFormats

import java.time.Instant

enum EmailRemovalStatus(val value: String) {
  case NotStarted extends EmailRemovalStatus("NOT_STARTED")
  case InProgress extends EmailRemovalStatus("IN_PROGRESS")
  case Success extends EmailRemovalStatus("SUCCESS")
  case Failed extends EmailRemovalStatus("FAILED")
  case Complete extends EmailRemovalStatus("COMPLETE")
}

object EmailRemovalStatus {
  def fromString(status: String): Option[EmailRemovalStatus] = values.find(_.value == status)

  implicit val emailRemovalStatusFormat: Format[EmailRemovalStatus] = Format(
    Reads {
      case JsString(status) =>
        fromString(status).fold[JsResult[EmailRemovalStatus]](JsError(s"Unknown emailRemoval status: $status"))(
          JsSuccess[EmailRemovalStatus](_)
        )
      case _ => JsError("Invalid input, String expected")
    },
    Writes(status => JsString(status.value))
  )
}

case class BulkEmailRemoval(
  _id: ObjectId,
  nino: String,
  sautr: String,
  emailId: String,
  status: EmailRemovalStatus,
  reason: Option[String] = None,
  uploadedUserId: String,
  uploadedSessionId: Option[String] = None,
  dateUploaded: Instant = instantNow(),
  fileName: Option[String] = None
)

object BulkEmailRemoval {
  implicit val objectIdFormat: Format[ObjectId] = MongoFormats.objectIdFormat
  implicit val bulkEmailRemovalFormat: OFormat[BulkEmailRemoval] = Json.format[BulkEmailRemoval]
}
