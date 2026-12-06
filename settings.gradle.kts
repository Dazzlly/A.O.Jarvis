pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "A.O.Jarvis"

include(":app")

// Security hardening: force patched versions for vulnerable transitive dependencies
// across all Gradle buildscript (plugin) and module configurations without altering
// app features or plugin versions.
gradle.beforeProject {
  val applySecurityDependencyOverrides: org.gradle.api.artifacts.Configuration.() -> Unit = {
    resolutionStrategy.eachDependency {
      when {
        requested.group == "org.bouncycastle" &&
          (requested.name == "bcprov-jdk18on" ||
            requested.name == "bcpkix-jdk18on" ||
            requested.name == "bcutil-jdk18on") -> {
          useVersion("1.87")
          because("Fix Bouncy Castle CVEs (Name Constraints bypass, GOST CTR reuse, timing channels, ASN.1, LDAP)")
        }

        requested.group == "io.netty" &&
          requested.name.startsWith("netty-") &&
          (requested.version == null || requested.version!!.startsWith("4.1.")) -> {
          useVersion("4.1.137.Final")
          because("Fix Netty 4.1.x CVEs (SNI bypass, HTTP/2 Rapid Reset/MadeYouReset, smuggling, decompression DoS, leaks)")
        }

        requested.group == "com.google.guava" && requested.name == "guava" -> {
          val isAndroidVariant = requested.version?.endsWith("-android") == true
          useVersion(if (isAndroidVariant) "33.7.2-android" else "33.7.2-jre")
          because("Fix Guava CompactHashMap/CompactHashSet/MapMakerInternalMap deserialization DoS")
        }

        requested.group == "org.jdom" && requested.name == "jdom2" -> {
          useVersion("2.0.6.1")
          because("Fix JDOM2 XXE injection (CVE-2021-33813)")
        }

        requested.group == "org.bitbucket.b_c" && requested.name == "jose4j" -> {
          useVersion("0.9.7")
          because("Fix jose4j compressed JWE DoS (CVE-2024-29371)")
        }

        requested.group == "org.apache.commons" && requested.name == "commons-lang3" -> {
          useVersion("3.20.0")
          because("Fix Apache Commons Lang uncontrolled recursion (CVE-2025-48924)")
        }

        requested.group == "org.apache.httpcomponents" && requested.name == "httpclient" -> {
          useVersion("4.5.14")
          because("Fix Apache HttpClient XSS vulnerability (< 4.5.13)")
        }
      }
    }
  }

  buildscript.configurations.all(applySecurityDependencyOverrides)
  configurations.all(applySecurityDependencyOverrides)
}
