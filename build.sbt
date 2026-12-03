ThisBuild / scalaVersion           := "2.13.18"
ThisBuild / crossScalaVersions     := Seq("2.13.18", "3.3.8")
ThisBuild / organization           := "com.permutive"
ThisBuild / versionPolicyIntention := Compatibility.BinaryAndSourceCompatible

addCommandAlias("ci-test", "fix --check; versionPolicyCheck; mdoc; publishLocal; +test")
addCommandAlias("ci-docs", "github; mdoc; headerCreateAll")
addCommandAlias("ci-publish", "versionCheck; github; ci-release")

ThisBuild / fileTransformers += ".github/workflows/ci.yml" -> { (content: String) =>
  content.replace(
    "      - name: Run `sbt ci-test`",
    """      - name: Install s2n-tls (needed to link the Scala Native tests)
      |        run: |
      |          /home/linuxbrew/.linuxbrew/bin/brew install s2n
      |          echo "LIBRARY_PATH=/home/linuxbrew/.linuxbrew/opt/s2n/lib" >> "$GITHUB_ENV"
      |          echo "LD_LIBRARY_PATH=/home/linuxbrew/.linuxbrew/opt/s2n/lib" >> "$GITHUB_ENV"
      |
      |      - name: Run `sbt ci-test`""".stripMargin
  )
}

lazy val documentation = project
  .enablePlugins(MdocPlugin)
  .dependsOn(`fs2-pubsub-pureconfig`)
  .settings(mdocAutoDependency := false)
  .settings(libraryDependencies ++= Dependencies.documentation)

lazy val `fs2-pubsub` = crossModule(JVMPlatform, NativePlatform)
  .enablePlugins(Http4sGrpcPlugin)
  .settings(libraryDependencies ++= Dependencies.`fs2-pubsub`.value)
  .settings(libraryDependencies ++= scalaVersion.value.on(2, 13)(Dependencies.grpc.value).getOrElse(Nil))
  .settings(libraryDependencies ++= scalaVersion.value.on(3)(Dependencies.grpc.value).getOrElse(Nil))
  .settings(libraryDependencies ~= {
    _.map(m => if (m.name == "http4s-grpc") m.excludeAll("com.thesamet.scalapb") else m)
  })
  .settings(Compile / PB.protoSources += crossProjectBaseDirectory.value / "src" / "main" / "protobuf")
  .settings(PB.generate / excludeFilter := "package.proto" || "http_request.proto" || "log_severity.proto")
  .settings(PB.generate / excludeFilter ~= (_ || new SimpleFileFilter(_.getPath.endsWith("/google/rpc/http.proto"))))
  .settings(scalacOptions += "-Wconf:src=src_managed/.*:s")
  .settings(Compile / PB.targets += scalapb.gen(grpc = false) -> (Compile / sourceManaged).value / "scalapb")
  .jvmSettings(libraryDependencies ++= Dependencies.`fs2-pubsub-jvm`)
  .jvmSettings(Test / fork := true)
  .jvmSettings(Test / run / fork := true)
  .nativeSettings(libraryDependencies += "io.github.cquiroz" %%% "scala-java-time" % "2.6.0")
  .nativeSettings(scalaVersion := "3.3.8", crossScalaVersions := Seq("3.3.8"))

lazy val `fs2-pubsub-pureconfig` = module
  .dependsOn(`fs2-pubsub`.jvm)
  .settings(libraryDependencies ++= Dependencies.`fs2-pubsub-pureconfig`)
