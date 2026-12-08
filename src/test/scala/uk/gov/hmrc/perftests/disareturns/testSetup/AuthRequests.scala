/*
 * Copyright 2025 HM Revenue & Customs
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

package uk.gov.hmrc.perftests.disareturns.testSetup

import play.api.libs.json.{JsObject, Json}
import play.api.libs.ws.DefaultBodyWritables.writeableOf_String
import play.api.libs.ws.ahc.StandaloneAhcWSClient
import uk.gov.hmrc.perftests.disareturns.constant.AppConfig.{ggSignInUrl, perfTestCredIdPrefix}
import uk.gov.hmrc.perftests.disareturns.models.{SetupAssertions, SetupFailure}

import javax.inject.Singleton
import java.util.UUID
import scala.concurrent.{ExecutionContext, Future}
import scala.concurrent.duration.DurationInt

@Singleton
class AuthRequests(ws: StandaloneAhcWSClient)(implicit ec: ExecutionContext) extends SetupAssertions {

  private val bearerPattern = "(?i)^Bearer\\s+\\S+$".r
  private val loginSettings = Json.obj("credentialStrength" -> "strong", "excludeGnapToken" -> true)

  def getApplicationBearerToken(): Future[String] =
    signIn(
      Json.obj(
        "credId"         -> UUID.randomUUID().toString,
        "affinityGroup"  -> "Organisation",
        "credentialRole" -> "User",
        "enrolments"     -> Json.arr(
          Json.obj(
            "key"         -> "HMRC-DISA-ORG",
            "identifiers" -> Json.arr(Json.obj("key" -> "ZREF", "value" -> "Z1234")),
            "state"       -> "Activated"
          )
        )
      )
    )

  def getAgentBearerToken(zReferences: Seq[String]): Future[String] =
    signIn(
      Json.obj(
        "credId"              -> s"$perfTestCredIdPrefix-${UUID.randomUUID()}",
        "affinityGroup"       -> "Agent",
        "enrolments"          -> Json.arr(
          Json.obj(
            "key"         -> "HMRC-AS-AGENT",
            "identifiers" -> Json.arr(
              Json.obj("key" -> "AgentReferenceNumber", "value" -> s"TARN0${zReferences.head.tail}")
            ),
            "state"       -> "Activated"
          )
        ),
        "delegatedEnrolments" -> zReferences.map { reference =>
          Json.obj(
            "key"               -> "HMRC-DISA-ORG",
            "identifiers"       -> Json.arr(Json.obj("key" -> "ZREF", "value" -> reference)),
            "delegatedAuthRule" -> "disa-auth"
          )
        }
      )
    )

  private def signIn(payload: JsObject): Future[String] =
    ws.url(ggSignInUrl)
      .withRequestTimeout(30.seconds)
      .addHttpHeaders("Content-Type" -> "application/json")
      .post(Json.stringify(loginSettings ++ payload))
      .map { response =>
        ensureSetup(
          response.status == 201,
          s"Failed to retrieve bearer token. Status=${response.status}, Body=${response.body}"
        )
        response
          .header("Authorization")
          .filter(bearerPattern.matches)
          .getOrElse(throw SetupFailure("Bearer token missing or invalid"))
      }
}
