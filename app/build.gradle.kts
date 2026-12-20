plugins{id("com.android.application");id("org.jetbrains.kotlin.android");id("org.jetbrains.kotlin.plugin.compose")}
android{
 namespace="com.mk.vip.hosting";compileSdk=34
 defaultConfig{applicationId="com.mk.vip.hosting";minSdk=24;targetSdk=28;versionCode=1;versionName="1.0"}
 val ks=System.getenv("KEYSTORE_PATH")
 val signed=ks!=null&&file(ks).exists()
 if(signed){signingConfigs{create("rel"){storeFile=file(ks!!);storePassword=System.getenv("KEYSTORE_PASSWORD");keyAlias=System.getenv("KEY_ALIAS");keyPassword=System.getenv("KEY_PASSWORD")}}}
 buildTypes{release{isMinifyEnabled=false;signingConfig=if(signed)signingConfigs.getByName("rel") else signingConfigs.getByName("debug")}}
 buildFeatures{compose=true}
 lint{abortOnError=false;checkReleaseBuilds=false}
 sourceSets["main"].assets.srcDir("../backend")
 compileOptions{sourceCompatibility=JavaVersion.VERSION_17;targetCompatibility=JavaVersion.VERSION_17}
 kotlinOptions{jvmTarget="17"}
}
dependencies{
 implementation(platform("androidx.compose:compose-bom:2024.06.00"))
 implementation("androidx.compose.ui:ui");implementation("androidx.compose.material3:material3")
 implementation("androidx.activity:activity-compose:1.9.0");implementation("androidx.core:core-ktx:1.13.1")
 implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
