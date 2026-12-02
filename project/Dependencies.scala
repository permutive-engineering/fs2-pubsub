import sbt._
import sbt.Keys._

import org.portablescala.sbtplatformdeps.PlatformDepsPlugin.autoImport._

object Dependencies {

  lazy val documentation = Seq(
    ("org.scalameta" %% "mdoc" % mdoc.BuildInfo.version).excludeAll(
      ExclusionRule(organization = "com.thesamet.scalapb", name = "lenses_2.13"),
      ExclusionRule(organization = "com.thesamet.scalapb", name = "scalapb-runtime_2.13")
    ),
    "com.permutive" %% "gcp-auth"            % "2.1.0",
    "org.http4s"    %% "http4s-ember-client" % "0.23.37"
  )

  lazy val grpc = Def.setting(
    Seq(
      "com.google.api.grpc" % "proto-google-cloud-pubsub-v1" % "1.155.0",
      "com.google.api.grpc" % "proto-google-common-protos"   % "2.76.0",
      "com.google.api.grpc" % "proto-google-iam-v1"          % "1.71.0",
      "com.google.protobuf" % "protobuf-java"                % "4.36.1"
    ).map(_ % "protobuf-src" intransitive ()) ++ Seq(
      "com.thesamet.scalapb" %%% "scalapb-runtime" % scalapb.compiler.Version.scalapbVersion % "protobuf",
      "com.thesamet.scalapb" %%% "scalapb-runtime" % scalapb.compiler.Version.scalapbVersion
    )
  )

  lazy val `fs2-pubsub` = Def.setting(
    Seq(
      "co.fs2"        %%% "fs2-core"                % "3.13.0",
      "com.permutive" %%% "common-types-gcp-http4s" % "2.1.0-SNAPSHOT",
      "io.circe"      %%% "circe-parser"            % "0.14.16",
      "org.http4s"    %%% "http4s-circe"            % "0.23.37",
      "org.http4s"    %%% "http4s-client"           % "0.23.37",
      "org.http4s"    %%% "http4s-dsl"              % "0.23.37"
    ) ++ Seq(
      "org.typelevel" %%% "munit-cats-effect" % "2.2.0"
    ).map(_ % Test)
  )

  // Only needed by the JVM-only integration tests (`PubSubSuite`), which run the emulator in testcontainers
  lazy val `fs2-pubsub-jvm` = Seq(
    "com.dimafeng"  %% "testcontainers-scala-munit" % "0.44.1",
    "com.permutive" %% "gcp-auth"                   % "2.1.0",
    "org.http4s"    %% "http4s-ember-client"        % "0.23.37",
    "org.slf4j"      % "slf4j-simple"               % "2.0.18"
  ).map(_ % Test)

  lazy val `fs2-pubsub-pureconfig` = Seq(
    "com.github.pureconfig" %% "pureconfig-http4s"           % "0.17.10",
    "com.permutive"         %% "common-types-gcp-pureconfig" % "2.0.0"
  )

}
