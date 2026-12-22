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
  .settings(PB.generate / includeFilter := new SimpleFileFilter(file => protos.exists(file.getPath.endsWith)))
  .settings(scalacOptions += "-Wconf:src=src_managed/.*:s")
  .settings(Compile / doc / scalacOptions ++= scalaVersion.value.on(2)("-skip-packages").toList)
  .settings(Compile / doc / scalacOptions ++= scalaVersion.value.on(2)("fs2.pubsub.grpc.internal").toList)
  .settings(Compile / PB.targets += scalapb.gen(grpc = false) -> (Compile / sourceManaged).value / "scalapb")
  .jvmSettings(libraryDependencies ++= Dependencies.`fs2-pubsub-jvm`)
  .jvmSettings(Test / fork := true)
  .jvmSettings(Test / run / fork := true)
  .nativeSettings(libraryDependencies += "io.github.cquiroz" %%% "scala-java-time" % "2.6.0")
  .nativeSettings(scalaVersion := "3.3.8", crossScalaVersions := Seq("3.3.8"))

lazy val `fs2-pubsub-pureconfig` = module
  .dependsOn(`fs2-pubsub`.jvm)
  .settings(libraryDependencies ++= Dependencies.`fs2-pubsub-pureconfig`)

/** The `.proto` files the library uses, with the files they import. Code is generated only for these. */
lazy val protos = Seq(
  "/google/package-opts.proto", "/google/iam/package-opts.proto", "/google/api/annotations.proto",
  "/google/api/client.proto", "/google/api/field_behavior.proto", "/google/api/http.proto",
  "/google/api/launch_stage.proto", "/google/api/resource.proto", "/google/iam/v1/iam_policy.proto",
  "/google/iam/v1/options.proto", "/google/iam/v1/policy.proto", "/google/protobuf/descriptor.proto",
  "/google/protobuf/duration.proto", "/google/protobuf/empty.proto", "/google/protobuf/field_mask.proto",
  "/google/protobuf/struct.proto", "/google/protobuf/timestamp.proto", "/google/pubsub/v1/pubsub.proto",
  "/google/pubsub/v1/schema.proto", "/google/type/expr.proto"
)
