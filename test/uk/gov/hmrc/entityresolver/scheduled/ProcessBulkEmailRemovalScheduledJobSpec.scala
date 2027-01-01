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

package uk.gov.hmrc.entityresolver.scheduled

import org.apache.pekko.actor.ActorSystem
import org.scalatest.BeforeAndAfterAll
import org.scalatest.concurrent.{Eventually, ScalaFutures}
import org.scalatestplus.mockito.MockitoSugar.mock
import play.api.Configuration
import play.api.inject.DefaultApplicationLifecycle
import uk.gov.hmrc.entityresolver.SpecBase
import uk.gov.hmrc.entityresolver.config.ProcessBulkEmailRemovalConfig
import uk.gov.hmrc.entityresolver.services.BulkEmailRemovalService

import java.util.concurrent.atomic.AtomicInteger
import scala.concurrent.{Future, Promise}

class ProcessBulkEmailRemovalScheduledJobSpec extends SpecBase with Eventually with ScalaFutures with BeforeAndAfterAll {
  implicit val system: ActorSystem = ActorSystem("test")
  import system.dispatcher

  override def afterAll(): Unit = system.terminate().futureValue

  val config = Configuration(
    "scheduling.processBulkEmailRemoval.initialDelay" -> "10ms",
    "scheduling.processBulkEmailRemoval.interval" -> "20ms",
    "scheduling.processBulkEmailRemoval.taskEnabled" -> true
  )

  val mockService: BulkEmailRemovalService = mock[BulkEmailRemovalService]

  val processBulkEmailRemovalConfig = ProcessBulkEmailRemovalConfig(config)

  private def withJob(result: Int => Future[Unit])(test: AtomicInteger => Unit): Unit = {
    val calls = new AtomicInteger()

    val lifecycle = new DefaultApplicationLifecycle
    new ProcessBulkEmailRemovalScheduledJob(mockService, lifecycle, processBulkEmailRemovalConfig)

    try test(calls)

    finally lifecycle.stop().futureValue
  }

  "ScheduledJob" should {
    "run repeatedly" in withJob(_ => Future.unit) { calls =>
      eventually(calls.get should be >= 3)
    }

    "keep running after a failure" in withJob { n =>
      if (n == 1) Future.failed(new RuntimeException("boom")) else Future.unit
    } { calls =>
      eventually(calls.get should be >= 2)
    }

    "not overlap runs" in {
      val gate = Promise[Unit]()
      withJob(_ => gate.future) { calls =>
        eventually(calls.get shouldBe 1)
        Thread.sleep(100) // several intervals pass
        calls.get shouldBe 1
        gate.success(())
      }
    }
}
