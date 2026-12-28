# AIPOS Password Manager — R8 optimization & shrinking rules
#
# Open-source / F-Droid friendly configuration:
# Keeps full R8 bytecode optimization, Compose inlining, dead-code elimination,
# and unused icon/resource shrinking while keeping class/method names readable
# in crash reports and preserving 100% compatibility with encrypted .aipos backups.

-dontobfuscate
-keepattributes Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# Respect @androidx.annotation.Keep everywhere
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Gson encrypted backup DTOs (serialized/deserialized by field name)
-keep class com.aipos.aipospm.ui.viewmodels.BackupPayload { *; }
-keep class com.aipos.aipospm.ui.viewmodels.AppSettingsBackup { *; }
-keep class com.aipos.aipospm.ui.viewmodels.CustomFieldBackup { *; }
-keep class com.aipos.aipospm.ui.viewmodels.CategoryBackup { *; }
-keep class com.aipos.aipospm.ui.viewmodels.PasswordBackup { *; }
-keep class com.aipos.aipospm.ui.viewmodels.ApiKeyBackup { *; }
-keep class com.aipos.aipospm.ui.viewmodels.PasskeyBackup { *; }
-keep class com.aipos.aipospm.data.VaultCustomField { *; }
-keep class com.aipos.aipospm.data.EntryFieldCodec$WireCustomField { *; }

# Persisted enums resolved via valueOf() from SharedPreferences, Room, and backups
-keep enum com.aipos.aipospm.data.SortOption { *; }
-keep enum com.aipos.aipospm.data.AppThemeMode { *; }
-keep enum com.aipos.aipospm.data.CategoryType { *; }
-keep enum com.aipos.aipospm.data.CustomFieldType { *; }
-keep enum com.aipos.aipospm.data.DefaultLandingTab { *; }
-keep enum com.aipos.aipospm.data.AppIconPreset { *; }
-keep enum com.aipos.aipospm.security.GeneratorMode { *; }
-keep enum com.aipos.aipospm.security.SeparatorPreset { *; }

# Compile-time-only JSR-305 annotations referenced by Tink (androidx.security:security-crypto)
-dontwarn javax.annotation.Nullable
-dontwarn javax.annotation.concurrent.GuardedBy

