# ==============================================================================
# AppofferNoty — Regras R8 / ProGuard (Release)
# Preserva modelos Firestore, kotlinx.serialization, Retrofit, Room,
# WorkManager, Hilt, ponte JNI nativa (lume_metrics) e SDKs Firebase.
# ==============================================================================

# ------------------------------------------------------------------------------
# 1. Atributos para stack traces legíveis, reflexão, anotações e genéricos
# ------------------------------------------------------------------------------
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-keepattributes Exceptions

# ------------------------------------------------------------------------------
# 2. Kotlin Metadata, Enums e anotações de preservação
# ------------------------------------------------------------------------------
-keep class kotlin.Metadata { *; }
-keepclassmembers enum com.example.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# ------------------------------------------------------------------------------
# 3. Modelos lidos pelo Cloud Firestore (toObject / toObjects por nome de campo)
# ------------------------------------------------------------------------------
# Todos os modelos em app/src/main/java/com/example/data/model (Models.kt)
-keep class com.example.data.model.** { *; }
-keepclassmembers class com.example.data.model.** {
    <fields>;
    <init>(...);
    public *** get*(...);
    public boolean is*(...);
    public void set*(...);
}

# Modelo de metadados de mídia lido via toObject/toObjects em CloudflareR2MediaRepository
-keep class com.example.data.repository.MediaAssetRecord { *; }
-keep class com.example.data.repository.MediaFolder { *; }
-keep class com.example.data.repository.MediaFolder$* { *; }

# Qualquer classe anotada com anotações de mapeamento do Firestore
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId *;
    @com.google.firebase.firestore.ServerTimestamp *;
    @com.google.firebase.firestore.PropertyName *;
    @com.google.firebase.firestore.Exclude *;
}

# ------------------------------------------------------------------------------
# 4. kotlinx.serialization (@Serializable e serializers gerados)
# ------------------------------------------------------------------------------
-keep,includedescriptorclasses class com.example.core.model.** { *; }

# Preserva Companion.serializer(...) e classes $$serializer geradas pelo plugin
-keepclassmembers class ** {
    static ** Companion;
}
-keepclasseswithmembers class **$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class **$**serializer {
    static ** INSTANCE;
}
-keep @kotlinx.serialization.Serializable class * {
    *;
}
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$$serializer {
    *;
}
-if @kotlinx.serialization.Serializable class **
-keep class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}

# ------------------------------------------------------------------------------
# 5. Retrofit 2 & OkHttp 4 (interfaces de API e tipos de resposta)
# ------------------------------------------------------------------------------
-keep interface com.example.data.remote.MercadoLivreApi { *; }
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation

# Preserva métodos anotados com verbos HTTP do Retrofit e suas assinaturas genéricas
-keepclasseswithmembers,allowshrinking class * {
    @retrofit2.http.* <methods>;
}
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-dontwarn kotlin.Unit
-dontwarn retrofit2.KotlinExtensions
-dontwarn retrofit2.KotlinExtensions$*
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ------------------------------------------------------------------------------
# 6. Room Database (Entidades, DAOs e classes _Impl geradas via KSP)
# ------------------------------------------------------------------------------
-keep class com.example.core.database.LumeCacheDatabase { *; }
-keep class com.example.core.database.LumeCacheDatabase_Impl { *; }
-keep class com.example.core.database.*_Impl { *; }
-keep @androidx.room.Entity class com.example.core.database.** { *; }
-keep @androidx.room.Dao interface com.example.core.database.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }

# ------------------------------------------------------------------------------
# 7. WorkManager & Hilt / Dagger (Workers, EntryPoints, ViewModels e AssistedInject)
# ------------------------------------------------------------------------------
-keep class com.example.LumeOfertasApp { *; }
-keep class com.example.worker.DealsSyncWorker { *; }
-keep class com.example.worker.DealsSyncWorker_* { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters, ...);
}
-keep class * extends androidx.work.WorkerFactory { *; }

-keep @dagger.hilt.android.HiltAndroidApp class * { *; }
-keep @dagger.hilt.android.AndroidEntryPoint class * { *; }
-keep @dagger.hilt.android.lifecycle.HiltViewModel class * { *; }
-keep @androidx.hilt.work.HiltWorker class * { *; }
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * {
    @javax.inject.Inject <init>(...);
    @dagger.assisted.AssistedInject <init>(...);
}
-keep class dagger.hilt.** { *; }
-keep class *_HiltModules* { *; }
-keep class *_Factory { *; }
-keep class *_AssistedFactory* { *; }
-keep class *_MembersInjector { *; }

# ------------------------------------------------------------------------------
# 8. Ponte JNI nativa C++ (liblume_metrics.so)
# ------------------------------------------------------------------------------
-keep class com.example.nativeengine.MetricsNativeBridge { *; }
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# ------------------------------------------------------------------------------
# 9. Firebase (Firestore, AI Logic, Auth, Remote Config, App Check) & Credenciais
# ------------------------------------------------------------------------------
# Firestore / gRPC / Protobuf (mantém contratos de reflexão e mensagens internas)
-keep class com.google.firebase.Timestamp { *; }
-keep class com.google.firebase.firestore.GeoPoint { *; }
-keep class com.google.firebase.firestore.Blob { *; }
-keep class com.google.firebase.firestore.DocumentReference { *; }
-keep class com.google.firebase.firestore.FieldValue { *; }
-keep class com.google.firestore.v1.** { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}

# Firebase AI Logic (modelos internos serializados em JSON / Ktor)
-keep class com.google.firebase.ai.** { *; }
-dontwarn io.ktor.**

# Firebase Auth, Remote Config e App Check (Play Integrity / reCAPTCHA / Debug)
-keep class com.google.firebase.auth.** { *; }
-keep class com.google.firebase.remoteconfig.** { *; }
-keep class com.google.firebase.appcheck.** { *; }
-keep class com.google.android.play.core.integrity.** { *; }
-keep class com.google.android.recaptcha.** { *; }

# Jetpack Credential Manager & Identity
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# ML Kit Subject Segmentation (recorte local de imagens de produto)
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# ------------------------------------------------------------------------------
# 10. SDK de Anúncios FrontMK (Banner, Intersticial e Premiado)
# ------------------------------------------------------------------------------
-keepattributes JavascriptInterface
-keep class com.unity3d.ads.** { *; }
-keep class com.unity3d.services.** { *; }
-keep class com.unity3d.scar.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-dontwarn com.unity3d.**

