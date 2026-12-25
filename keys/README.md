# Release signing key

Nothing in this folder except this README is committed (see `.gitignore`).

Create a key once:

```
keytool -genkeypair -v -keystore keys/workouts-release.jks -alias workouts \
  -keyalg RSA -keysize 4096 -validity 36500
```

Then create `keys/keystore.properties`:

```
storeFile=keys/workouts-release.jks
storePassword=<your store password>
keyAlias=workouts
keyPassword=<your key password>
```

`./gradlew assembleRelease` signs with it when the file exists. Without it the release APK is
unsigned.

Keep the `.jks` and the passwords safe and backed up, and never commit them. Android only lets
an app update itself if the new APK is signed with the same key; if the key is lost, the only way
to install a new version is to uninstall the old one (which deletes its data) and restore from a
JSON export.
