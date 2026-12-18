plugins {
    id("org.jetbrains.intellij.platform") version "2.17.0"
}

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        // 默认按旗舰版构建；沙箱验证可加 -PuseCommunity 改用社区版（无需授权）
        if (providers.gradleProperty("useCommunity").isPresent) {
            intellijIdeaCommunity("2024.1.7")
        } else {
            intellijIdea("2024.1.7")
        }
    }
    implementation("com.google.code.gson:gson:2.11.0")
    testImplementation("junit:junit:4.13.2")
}

intellijPlatform {
    pluginConfiguration {
        version = "2.7.0"

        ideaVersion {
            sinceBuild = "241"
            untilBuild = provider { null }
        }
    }
}
