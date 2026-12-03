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

import scala.concurrent.duration._
import scala.io.Source

import cats.effect.IO
import cats.effect.Resource

import org.http4s.Uri

/** Starts a fresh Pub/Sub emulator and returns its URI.
  *
  * testcontainers is JVM-only, so this drives the `docker` CLI directly with the same image and command.
  */
object PubSubEmulator {

  def resource: Resource[IO, Uri] =
    Resource.make {
      docker(
        "run", "-d", "-p", "127.0.0.1::8085", "google/cloud-sdk:emulators", "gcloud", "beta", "emulators", "pubsub",
        "start", "--project=test-project", "--host-port=0.0.0.0:8085"
      ).map(_.linesIterator.toList.last) // the container id; docker may print warnings first
    }(id => docker("rm", "-f", id).void)
      .evalTap(awaitStarted)
      .evalMap(id => docker("port", id, "8085"))
      .map(port => Uri.unsafeFromString(s"http://${port.linesIterator.next()}"))

  private def awaitStarted(id: String): IO[Unit] =
    docker("logs", id)
      .map(_.contains("Server started, listening on 8085"))
      .ifM(IO.unit, IO.sleep(500.millis) >> awaitStarted(id))
      .timeout(2.minutes)

  private def docker(args: String*): IO[String] =
    IO.blocking {
      val process = new ProcessBuilder(("docker" +: args): _*).redirectErrorStream(true).start()
      val output  = Source.fromInputStream(process.getInputStream).mkString.trim
      (process.waitFor(), output)
    }.flatMap {
      case (0, output) => IO.pure(output)
      case (_, output) => IO.raiseError(new RuntimeException(s"docker ${args.mkString(" ")} failed: $output"))
    }

}
