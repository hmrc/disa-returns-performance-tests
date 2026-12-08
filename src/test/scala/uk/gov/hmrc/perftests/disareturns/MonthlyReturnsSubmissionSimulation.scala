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

package uk.gov.hmrc.perftests.disareturns

import com.typesafe.config.ConfigFactory
import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.apache.pekko.pattern.{after => afterDelay}
import uk.gov.hmrc.performance.simulation.PerformanceTestRunner
import uk.gov.hmrc.perftests.disareturns.MonthlyReconciliationReportRequests._
import uk.gov.hmrc.perftests.disareturns.MonthlyReturnsDeclarationRequest._
import uk.gov.hmrc.perftests.disareturns.MonthlyReturnsSubmissionRequests._
import uk.gov.hmrc.perftests.disareturns.models.{Applications, IsaManagers}
import uk.gov.hmrc.perftests.disareturns.testSetup.BaseRequests
import uk.gov.hmrc.perftests.disareturns.util.{DirectMemoryLogger, LoadSizing}

import java.util.concurrent._
import scala.concurrent.Await
import scala.concurrent.duration.DurationInt
import scala.jdk.DurationConverters._

class MonthlyReturnsSubmissionSimulation extends PerformanceTestRunner with BaseRequests {

  var setupIsaManagers: IsaManagers                   = _
  var setupIsaApplications: Applications              = _
  var memoryLoggerScheduler: ScheduledExecutorService = _

  private def userCount(journeyId: String): Int =
    definitions(labels)
      .find(_.id == journeyId)
      .map { journey =>
        LoadSizing.userCount(
          smoke = runSingleUserJourney,
          journeyLoad = journey.load,
          loadFactor = loadFactor,
          rampUpTime = rampUpTime,
          constantRateTime = constantRateTime,
          rampDownTime = rampDownTime
        )
      }
      .getOrElse(0)

  private val allocatedReferences       = LoadSizing.allocate(
    declarationCount = userCount("post-declare-monthly-returns"),
    submissionCount = userCount("post-submit-monthly-returns"),
    reconciliationCount = userCount("get-reconciliation-report")
  )
  private val declarationZReferences    = allocatedReferences.declaration
  private val submissionZReferences     = allocatedReferences.submission
  private val reconciliationZReferences = allocatedReferences.reconciliation
  private val nonDeclarationZReferences = submissionZReferences ++ reconciliationZReferences

  private val callbackRequests       = Seq.fill(if (runSingleUserJourney) 1 else 5)(submitReconciliationReportReadyCallback)
  private val declarationRequests    = Seq(submitMonthlyReturn, submitDeclaration) ++ callbackRequests
  private val reconciliationRequests =
    Seq(getFirstReconciliationReportPage, getNextReconciliationReportPage) ++
      Option.when(runSingleUserJourney)(rejectUnassignedReconciliationReference)

  private val setupAndCleanupTimeout = 2.minutes
  private val cleanupGracePeriod     = ConfigFactory.load().getDuration("perftest.cleanupGracePeriod").toScala

  before {
    val setup = for {
      managers     <- setupZReferences(declarationZReferences, nonDeclarationZReferences)
      _             = setupIsaManagers = managers
      applications <- setupApplications()
      _             = setupIsaApplications = applications
    } yield ()

    Await.result(setup, setupAndCleanupTimeout)

    memoryLoggerScheduler = Executors.newSingleThreadScheduledExecutor()

    memoryLoggerScheduler.scheduleAtFixedRate(
      new Runnable {
        override def run(): Unit = DirectMemoryLogger.log()
      },
      0,
      5,
      TimeUnit.SECONDS
    )
  }

  after {
    if (memoryLoggerScheduler != null) {
      memoryLoggerScheduler.shutdownNow()
    }

    Await.result(
      afterDelay(cleanupGracePeriod, system.scheduler)(
        testDataCleanUp(Option(setupIsaApplications))
      ),
      cleanupGracePeriod + setupAndCleanupTimeout
    )
  }

  val appFeeder: ChainBuilder =
    feed(
      Iterator
        .continually(setupIsaApplications.applications)
        .flatten
        .map { im =>
          Map("clientId" -> im.clientId, "applicationId" -> im.applicationId)
        }
    )

  private def referenceFeeder(offset: Int, count: Int): ChainBuilder =
    feed(
      Iterator.range(offset, offset + count).map { index =>
        val im = setupIsaManagers.isaManager(index)
        Map(
          "isaManagerReference" -> im.zRef,
          "bearerToken"         -> im.bearerToken
        )
      }
    )

  val declarationFeeder: ChainBuilder = referenceFeeder(offset = 0, count = declarationZReferences.size)

  val submissionOnlyFeeder: ChainBuilder =
    referenceFeeder(offset = declarationZReferences.size, count = submissionZReferences.size)

  val reconciliationReportZRefFeeder: ChainBuilder =
    referenceFeeder(
      offset = declarationZReferences.size + submissionZReferences.size,
      count = reconciliationZReferences.size
    )

  setup(
    "post-submit-monthly-returns",
    "POST Submit Monthly Return"
  ).withActions(
    (submissionOnlyFeeder.actionBuilders ++ appFeeder.actionBuilders)*
  ).withRequests(
    submitMonthlyReturn
  )

  setup(
    "post-declare-monthly-returns",
    "POST Declare Monthly Return"
  ).withActions(
    (declarationFeeder.actionBuilders ++ appFeeder.actionBuilders)*
  ).withRequests(
    declarationRequests*
  )

  setup(
    "get-reconciliation-report",
    "Get Reconciliation Report"
  ).withActions(
    reconciliationReportZRefFeeder.actionBuilders*
  ).withRequests(
    reconciliationRequests*
  )

  runSimulation()
}
