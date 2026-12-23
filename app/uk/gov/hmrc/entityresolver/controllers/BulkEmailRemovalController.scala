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

package uk.gov.hmrc.entityresolver.controllers

import play.api.Logger
import play.api.libs.json.JsValue
import play.api.mvc.{Action, ControllerComponents}
import uk.gov.hmrc.entityresolver.models.{BulkEmailRemoval, FraudEmailPayload, FraudEmailPayloadStatus}
import uk.gov.hmrc.entityresolver.services.BulkEmailRemovalService
import uk.gov.hmrc.play.bootstrap.backend.controller.BackendController

import javax.inject.{Inject, Singleton}

@Singleton
class BulkEmailRemovalController @Inject() (service:BulkEmailRemovalService,
                                             cc: ControllerComponents
                                           ) extends BackendController(cc) {

  def retrieveEmailRecord(): Action[JsValue] = Action.async(parse.json) { implicit request =>
    withJsonBody[FraudEmailPayload] {
      service.findEmailRecordByTaxIdsAndEmail
    }
  }

  def createEmailRecord(): Action[JsValue] = Action.async(parse.json) { implicit request =>
    withJsonBody[BulkEmailRemoval] {
      service.createEmailRecord
    }
  }

  def updateEmailRecordStatus(): Action[JsValue] = Action.async(parse.json) { implicit request =>
    withJsonBody[FraudEmailPayloadStatus] {
      service.updateEmailRecordStatus
    }
  }

}
