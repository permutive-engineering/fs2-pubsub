/*
 * Copyright 2019-2026 Permutive Ltd. <https://permutive.com>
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

package fs2.pubsub

import java.nio.charset.StandardCharsets.UTF_8

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import cats.syntax.all._

import fs2.Stream
import fs2.pubsub.dsl.subscriber.SubscriberStep
import munit.FunSuite

class MessageDecoderSuite extends FunSuite {

  val attributes = Map("kind" -> "greeting")

  val message = "hello".getBytes(UTF_8)

  val decoder = MessageDecoder.withAttributes[String] { (bytes, attributes) =>
    s"${attributes.getOrElse("kind", "none")}: ${new String(bytes, UTF_8)}".asRight
  }

  test("decoders ignore the attributes by default") {
    val result = MessageDecoder[String].decode(message, attributes)

    assertEquals(result, "hello".asRight[Throwable])
  }

  test("withAttributes decodes with the attributes, or an empty map without them") {
    val result = (decoder.decode(message, attributes), decoder.decode(message))

    val expected = ("greeting: hello".asRight[Throwable], "none: hello".asRight[Throwable])

    assertEquals(result, expected)
  }

  test("map and emap keep the attributes") {
    val result = (
      decoder.map(_.toUpperCase).decode(message, attributes),
      decoder.emap(_.length.asRight[Throwable]).decode(message, attributes)
    )

    val expected = ("GREETING: HELLO".asRight[Throwable], 15.asRight[Throwable])

    assertEquals(result, expected)
  }

  test("records decode with their attributes") {
    implicit val messageDecoder: MessageDecoder[String] = decoder

    val result = (
      record.as[String].map(_.value),
      PubSubRecord.Subscriber.WithPayload.fromSubscriber(record).map(_.as[String].map(_.value))
    )

    val expected = ("greeting: hello".some.asRight[Throwable], "greeting: hello".asRight[Throwable].some)

    assertEquals(result, expected)
  }

  test("decodeTo decodes with the attributes of each record") {
    implicit val messageDecoder: MessageDecoder[String] = decoder

    val result = SubscriberStep[IO](Stream(record), PartialFunction.empty)
      .decodeTo[String]
      .subscribe
      .map(_.value)
      .compile
      .toList
      .unsafeRunSync()

    assertEquals(result, List("greeting: hello".some))
  }

  def record = PubSubRecord.Subscriber[IO, Array[Byte]](
    message.some,
    attributes,
    None,
    None,
    None,
    AckId("ack-id"),
    IO.unit,
    IO.unit,
    _ => IO.unit
  )

}
