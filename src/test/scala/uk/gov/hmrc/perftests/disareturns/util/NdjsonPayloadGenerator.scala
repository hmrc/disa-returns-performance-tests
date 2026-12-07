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

package uk.gov.hmrc.perftests.disareturns.util

import com.typesafe.config.{Config, ConfigFactory}
import play.api.libs.json.{JsValue, Json}
import uk.gov.hmrc.perftests.disareturns.models.isaAccounts.{LifetimeISASubscriptionPayload, LiftimeISAClosurePayload, StandardISAClosurePayload, StandardISASubscriptionPayload}

import java.nio.file.{Files, Paths, StandardOpenOption}

object NdjsonPayloadGenerator extends NdjsonSupport {
  private val config: Config           = ConfigFactory.load()
  private val numOfIsaAccountSets: Int = config.getInt("monthlyReturnsTestPayload.numOfIsaAccountSets")

  private val firstName: String               = "John"
  private val lastName: String                = "Smith"
  private val dateOfBirth: String             = "1980-01-22"
  private val dateOfFirstSubscription: String = "2025-01-22"
  private val dateOfLastSubscription: String  = "2025-06-01"
  private val closureDate: String             = "2025-07-01"
  private val monetaryValue: Double           = 2500.23

  def getLISASubscriptionPayload(
    nino: String,
    accountNumber: String
  ): LifetimeISASubscriptionPayload = LifetimeISASubscriptionPayload(
    accountNumber = accountNumber,
    nino = nino,
    firstName = firstName,
    middleName = "LISA Subscription model",
    lastName = lastName,
    dateOfBirth = dateOfBirth,
    amountTransferredIn = monetaryValue,
    amountTransferredOut = monetaryValue,
    dateOfLastSubscription = dateOfLastSubscription,
    totalCurrentYearSubscriptionsToDate = monetaryValue,
    marketValueOfAccount = monetaryValue,
    isaType = "LIFETIME",
    dateOfFirstSubscription = dateOfFirstSubscription,
    lisaQualifyingAddition = monetaryValue,
    lisaBonusClaim = monetaryValue
  )

  def getLISAClosurePayload(
    nino: String,
    accountNumber: String
  ): LiftimeISAClosurePayload = LiftimeISAClosurePayload(
    accountNumber = accountNumber,
    nino = nino,
    firstName = firstName,
    middleName = "LISA Closure model",
    lastName = lastName,
    dateOfBirth = dateOfBirth,
    amountTransferredIn = monetaryValue,
    amountTransferredOut = monetaryValue,
    dateOfLastSubscription = dateOfLastSubscription,
    totalCurrentYearSubscriptionsToDate = monetaryValue,
    marketValueOfAccount = monetaryValue,
    isaType = "LIFETIME",
    dateOfFirstSubscription = dateOfFirstSubscription,
    closureDate = closureDate,
    reasonForClosure = "CLOSED",
    lisaQualifyingAddition = monetaryValue,
    lisaBonusClaim = monetaryValue
  )

  def getSISASubscriptionPayload(
    nino: String,
    accountNumber: String
  ): StandardISASubscriptionPayload = StandardISASubscriptionPayload(
    accountNumber = accountNumber,
    nino = nino,
    firstName = firstName,
    middleName = "SISA subscription model",
    lastName = lastName,
    dateOfBirth = dateOfBirth,
    amountTransferredIn = monetaryValue,
    amountTransferredOut = monetaryValue,
    dateOfLastSubscription = dateOfLastSubscription,
    totalCurrentYearSubscriptionsToDate = monetaryValue,
    marketValueOfAccount = monetaryValue,
    isaType = "STOCKS_AND_SHARES",
    flexibleIsa = false
  )

  def getSISAClosurePayload(
    nino: String,
    accountNumber: String
  ): StandardISAClosurePayload = StandardISAClosurePayload(
    accountNumber = accountNumber,
    nino = nino,
    firstName = firstName,
    middleName = "SISA closure model",
    lastName = lastName,
    dateOfBirth = dateOfBirth,
    amountTransferredIn = monetaryValue,
    amountTransferredOut = monetaryValue,
    dateOfLastSubscription = dateOfLastSubscription,
    totalCurrentYearSubscriptionsToDate = monetaryValue,
    marketValueOfAccount = monetaryValue,
    isaType = "INNOVATIVE_FINANCE",
    flexibleIsa = false,
    closureDate = closureDate,
    reasonForClosure = "VOID"
  )

  private val isaAccountBuilders: Seq[(String, String) => JsValue] = Seq(
    (nino, acc) => Json.toJson(getLISASubscriptionPayload(nino, acc)),
    (nino, acc) => Json.toJson(getLISAClosurePayload(nino, acc)),
    (nino, acc) => Json.toJson(getSISASubscriptionPayload(nino, acc)),
    (nino, acc) => Json.toJson(getSISAClosurePayload(nino, acc))
  )

  private def generateEachIsaAccountType(): Seq[JsValue] =
    isaAccountBuilders.map { build =>
      val nino    = RandomDataGenerator.generateNino()
      val account = RandomDataGenerator.generateAccountNumber()
      build(nino, account)
    }

  def generateNdjsonPayload(): String = {
    val allEvents: Seq[JsValue] = Seq.fill(numOfIsaAccountSets)(generateEachIsaAccountType()).flatten
    toNdjson(allEvents)
  }

  def generateNdjsonFile(filePath: String): String = {
    val ndjson = generateNdjsonPayload()
    val path   = Paths.get(filePath)
    Files.write(path, ndjson.getBytes("UTF-8"), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
    filePath
  }

}
