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

import scala.concurrent.duration._

import cats.effect.IO
import cats.effect.Ref
import cats.effect.unsafe.implicits.global
import cats.syntax.all._

import fs2.Chunk
import fs2.Stream
import fs2.pubsub.dsl.subscriber.ErrorHandlerStep
import fs2.pubsub.dsl.subscriber.SubscribeStep
import fs2.pubsub.dsl.subscriber.SubscriberStep
import munit.FunSuite
import org.http4s.HttpApp
import org.http4s.client.Client
import org.http4s.syntax.all._

class PubSubSubscriberSuite extends FunSuite {

  test("PubSubSubscriber can be created from configuration class") {
    val config = PubSubSubscriber.Config(
      projectId = ProjectId.random(),
      subscription = Subscription("my-subscription"),
      uri = uri"localhost:8080",
      batchSize = 10,
      maxLatency = 1.second,
      readMaxMessages = 100,
      readConcurrency = 3
    )

    val client: Client[IO] = Client.fromHttpApp(HttpApp.notFound[IO])

    val subscriber = PubSubSubscriber
      .http[IO]
      .fromConfig(config)
      .httpClient(client)
      .noRetry
      .noErrorHandling
      .raw

    assert(subscriber.isInstanceOf[Stream[IO, PubSubRecord.Subscriber[IO, Array[Byte]]]])
  }

  test("subscribeAndEnsurePayload keeps the chunks of the underlying stream") {
    val result = for {
      acked  <- Ref.of[IO, List[String]](Nil)
      records = List("a".some, none, "c".some, "d".some, "e".some).zipWithIndex.map { case (value, index) =>
                  PubSubRecord.Subscriber[IO, String](
                    value,
                    Map.empty,
                    None,
                    None,
                    None,
                    AckId(s"ack-$index"),
                    acked.update(s"ack-$index" :: _),
                    IO.unit,
                    _ => IO.unit
                  )
                }
      stream = Stream.chunk(Chunk.from(records.take(3))) ++ Stream.chunk(Chunk.from(records.drop(3)))
      sizes <- SubscribeStep(stream).subscribeAndEnsurePayload.chunks.map(_.size).compile.toList
      acks  <- acked.get
    } yield (sizes, acks)

    assertEquals(result.unsafeRunSync(), (List(2, 2), List("ack-1")))
  }

  test("decodeTo nacks the records that do not decode") {
    val result = for {
      nacked  <- Ref.of[IO, List[String]](Nil)
      decoded <- SubscriberStep[IO](Stream.emits(records(nacked)), PartialFunction.empty)
                   .decodeTo[Int]
                   .subscribe
                   .map(_.value)
                   .compile
                   .toList
      nacks <- nacked.get
    } yield (decoded, nacks)

    assertEquals(result.unsafeRunSync(), (List(1.some), List("ack-1")))
  }

  test("decodeTo leaves the records that do not decode to an error handler that handles them") {
    val result = for {
      nacked  <- Ref.of[IO, List[String]](Nil)
      handled <- Ref.of[IO, List[String]](Nil)
      handler  = PartialFunction.fromFunction[(PubSubSubscriber.Operation[IO], Throwable), IO[Unit]] {
                  case (PubSubSubscriber.Operation.Decode(record), _) => handled.update(record.ackId.value :: _)
                  case _                                              => IO.unit
                }
      _       <- SubscriberStep[IO](Stream.emits(records(nacked)), handler).decodeTo[Int].subscribe.compile.drain
      nacks   <- nacked.get
      handles <- handled.get
    } yield (nacks, handles)

    assertEquals(result.unsafeRunSync(), (Nil, List("ack-1")))
  }

  test("noErrorHandling leaves the records that do not decode to be nacked") {
    val noErrorHandling =
      new ErrorHandlerStep[IO, PartialFunction[(PubSubSubscriber.Operation[IO], Throwable), IO[Unit]]] {

        override def errorHandler(
            handler: PartialFunction[(PubSubSubscriber.Operation[IO], Throwable), IO[Unit]]
        ): PartialFunction[(PubSubSubscriber.Operation[IO], Throwable), IO[Unit]] = handler

      }.noErrorHandling

    val result = for {
      nacked <- Ref.of[IO, List[String]](Nil)
      _      <- SubscriberStep[IO](Stream.emits(records(nacked)), noErrorHandling).decodeTo[Int].subscribe.compile.drain
      nacks  <- nacked.get
    } yield nacks

    assertEquals(result.unsafeRunSync(), List("ack-1"))
  }

  implicit val int: MessageDecoder[Int] =
    MessageDecoder[String].emap(_.toIntOption.toRight(new IllegalArgumentException("Not a number")))

  def records(nacked: Ref[IO, List[String]]) = List("1", "x").zipWithIndex.map { case (value, index) =>
    PubSubRecord.Subscriber[IO, Array[Byte]](
      value.getBytes(UTF_8).some,
      Map.empty,
      None,
      None,
      None,
      AckId(s"ack-$index"),
      IO.unit,
      nacked.update(s"ack-$index" :: _),
      _ => IO.unit
    )
  }

}
