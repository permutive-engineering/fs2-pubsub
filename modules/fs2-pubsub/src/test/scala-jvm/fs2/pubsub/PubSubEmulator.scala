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

import cats.effect.IO
import cats.effect.Resource
import cats.syntax.all._

import com.dimafeng.testcontainers.GenericContainer
import org.http4s.Uri
import org.testcontainers.containers.wait.strategy.Wait

/** Starts a fresh Pub/Sub emulator (via testcontainers) and returns its URI. */
object PubSubEmulator {

  def resource: Resource[IO, Uri] =
    Resource.fromAutoCloseable(IO(container).flatTap(container => IO(container.start()))).map(_.uri)

  case object container
      extends GenericContainer(
        "google/cloud-sdk:emulators",
        command = "gcloud" :: "beta" :: "emulators" :: "pubsub" :: "start" :: "--project=test-project"
          :: "--host-port=0.0.0.0:8085" :: Nil,
        exposedPorts = Seq(8085),
        waitStrategy = Wait.forLogMessage(".*Server started, listening on 8085.*", 1).some
      ) {

    def uri = Uri.unsafeFromString(s"http://localhost:${mappedPort(8085)}")

  }

}
