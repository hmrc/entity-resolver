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

package uk.gov.hmrc.entityresolver.scheduled

import controllers.Execution.trampoline
import org.apache.pekko.Done
import org.apache.pekko.actor.ActorSystem
import org.apache.pekko.stream.scaladsl.{ Keep, Sink, Source }
import play.api.Logging
import play.api.inject.ApplicationLifecycle
import uk.gov.hmrc.entityresolver.config.ProcessBulkEmailRemovalConfig
import uk.gov.hmrc.entityresolver.instantNow
import uk.gov.hmrc.entityresolver.services.BulkEmailRemovalService

import javax.inject.Inject
import scala.concurrent.Future
import scala.util.control.NonFatal

class ProcessBulkEmailRemovalScheduledJob @Inject() (
  emailRemovalService: BulkEmailRemovalService,
  lifecycle: ApplicationLifecycle,
  config: ProcessBulkEmailRemovalConfig
)(implicit actorSystem: ActorSystem)
    extends Logging {

  if (config.taskEnabled) {
    start()
  }

  def start(): Unit = {
    logger.warn(
      s"Bulk Email Removal Stream starting: initialDelay: ${config.initialDelay}, interval: ${config.interval}"
    )

    val (cancellable, done: Future[Done]) = Source
      .tick(initialDelay = config.initialDelay, interval = config.interval, tick = ())
      .mapAsync(1) { _ =>
        Future.unit
          .flatMap { _ =>
            emailRemovalService.processOutstandingItemAsUnit
          }
          .recover { case NonFatal(ex) => logger.error("Job failed", ex) }
      }
      .toMat(Sink.ignore)(Keep.both)
      .run()

    lifecycle.addStopHook { () =>
      logger.warn("Cancelling processing Bulk Email Removal stream...")
      cancellable.cancel()
      done.map(_ => ()) // waits for the in-flight item
    }
  }
}
