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
import org.scalatest.concurrent.{ Eventually, ScalaFutures }
import org.scalatestplus.mockito.MockitoSugar.mock
import play.api.Configuration
import play.api.inject.DefaultApplicationLifecycle
import play.api.libs.json.Format
import uk.gov.hmrc.entityresolver.SpecBase
import uk.gov.hmrc.entityresolver.config.ProcessBulkEmailRemovalConfig
import uk.gov.hmrc.entityresolver.models.BulkEmailRemoval
import uk.gov.hmrc.entityresolver.repository.BulkEmailRemovalRepository
import uk.gov.hmrc.entityresolver.services.BulkEmailRemovalService
import uk.gov.hmrc.play.audit.http.connector.AuditConnector

import java.util.concurrent.atomic.AtomicInteger
import scala.concurrent.{ Future, Promise }
import uk.gov.hmrc.entityresolver.models.BulkEmailRemoval.bulkEmailRemovalFormat

class ProcessBulkEmailRemovalScheduledJobSpec
    extends SpecBase with Eventually with ScalaFutures with BeforeAndAfterAll {

  implicit val system: ActorSystem = ActorSystem("test")
  import system.dispatcher

  override def afterAll(): Unit = system.terminate().futureValue

  val config = Configuration(
    "scheduling.processBulkEmailRemoval.initialDelay" -> "10ms",
    "scheduling.processBulkEmailRemoval.interval"     -> "20ms",
    "scheduling.processBulkEmailRemoval.taskEnabled"  -> true
  )

  val mockService: BulkEmailRemovalService = mock[BulkEmailRemovalService]
  val mockRepo: BulkEmailRemovalRepository = mock[BulkEmailRemovalRepository]
  val mockAuditConnector: AuditConnector = mock[AuditConnector]

  val processBulkEmailRemovalConfig = ProcessBulkEmailRemovalConfig(config)

  private def withJob(result: Int => Future[Unit])(test: AtomicInteger => Unit): Unit = {
    val calls = new AtomicInteger()

    val service = new BulkEmailRemovalService(mockRepo, mockAuditConnector, "entity-resolver") {
      override def processOutstandingItemAsUnit(implicit tFormat: Format[BulkEmailRemoval]): Future[Unit] = result(
        calls.incrementAndGet()
      )
    }

    val lifecycle = new DefaultApplicationLifecycle

    new ProcessBulkEmailRemovalScheduledJob(service, lifecycle, processBulkEmailRemovalConfig)

    try test(calls)

    finally lifecycle.stop().futureValue
  }

  "ProcessBulkEmailRemovalScheduledJob" should {
    "run repeatedly" in withJob(_ => Future.unit) { calls =>
      eventually(calls.get should be >= 3)
    }

    "keep running after a failure" in withJob { n =>
      if (n == 1) Future.failed(new RuntimeException("error occurred")) else Future.unit
    } { calls =>
      eventually(calls.get should be >= 2)
    }

    "not overlap runs" in {
      val sleepTimeInMs = 100
      val gate = Promise[Unit]()

      withJob(_ => gate.future) { calls =>
        eventually(calls.get shouldBe 1)
        Thread.sleep(sleepTimeInMs) // several intervals pass

        calls.get shouldBe 1
        gate.success(())
      }
    }
  }
}
