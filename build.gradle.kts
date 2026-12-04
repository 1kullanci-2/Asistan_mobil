// Yerel model kütüphanesi çok yeni bir Java sürümüyle derlenmiş; eski AGP'nin D8'i bunu okuyamıyor, bu yüzden daha yeni D8/R8 kullanılır.
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("com.android.tools:r8:[8.13,9)")
    }
}

plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
}
