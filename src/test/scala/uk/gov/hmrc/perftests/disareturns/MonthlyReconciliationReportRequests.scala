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

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import io.gatling.http.request.builder.HttpRequestBuilder
import uk.gov.hmrc.perftests.disareturns.constant.AppConfig._
import uk.gov.hmrc.perftests.disareturns.constant.Headers.headerOnlyWithBearerToken

object MonthlyReconciliationReportRequests {

  val submitReconciliationReportReadyCallback: HttpRequestBuilder =
    http("POST Reconciliation report ready callback")
      .post(s"$disaReturnsHost$disaReturnsCallbackPath#{isaManagerReference}")
      .check(status.is(204))

  val getFirstReconciliationReportPage: HttpRequestBuilder =
    http("GET first reconciliation report page")
      .get(s"$disaReturnsHost$disaReturnsRoute#{isaManagerReference}$reconciliationReportPath")
      .queryParam("limit", 500)
      .headers(headerOnlyWithBearerToken)
      .check(
        status.is(200),
        jsonPath("$.returnResults").exists,
        jsonPath("$.nextCursor").ofType[String].saveAs("nextCursor")
      )

  val getNextReconciliationReportPage: HttpRequestBuilder =
    http("GET next reconciliation report page")
      .get(s"$disaReturnsHost$disaReturnsRoute#{isaManagerReference}$reconciliationReportPath")
      .queryParam("cursor", session => session("nextCursor").validate[String])
      .queryParam("limit", 500)
      .headers(headerOnlyWithBearerToken)
      .check(
        status.is(200),
        jsonPath("$.returnResults").exists,
        jsonPath("$.nextCursor").notExists
      )

  val rejectUnassignedReconciliationReference: HttpRequestBuilder =
    http("Reject reconciliation for an unassigned Z-reference")
      .get(s"$disaReturnsHost${disaReturnsRoute}Z099999$reconciliationReportPath")
      .headers(headerOnlyWithBearerToken)
      .check(status.is(403), jsonPath("$.code").is("AGENT_CLIENT_RELATIONSHIP_NOT_FOUND"))
}
