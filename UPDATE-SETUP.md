# Athena APK publiceren en bijwerken

Een geslaagde `assembleRelease`-build controleert de APK-handtekening en voegt daarna een APK toe aan de vaste GitHub Release **Athena VERSION_NAME** (momenteel **Athena 1.0.0**). De bestandsnaam is `Athena VERSION_NAME build N.apk`, bijvoorbeeld `Athena 1.0.0 build 7.apk`. Er wordt geen nieuwe release of tag per build aangemaakt. De upload zoekt de vaste release op tag `1.03` en houdt de zichtbare releasetitel gelijk aan `Athena VERSION_NAME`. Gebruik Android Studio **Build → Generate Signed Bundle / APK → APK → release**, of voer `.\release.ps1` uit. De upload gebruikt `gh`, dat op deze computer bij `YvedD/Athena` moet zijn aangemeld.

De app controleert de assets in deze vaste release en biedt het hoogste buildnummer aan. Na een geslaagde upload wordt `BUILD_NUMBER` in `app/version.properties` lokaal met één verhoogd. Neem die wijziging mee wanneer je de broncode commit en pusht; pas `VERSION_NAME` alleen aan als de app-versie verandert.

Vereist in `local.properties` (of als omgevingsvariabelen): `ATHENA_SIGNING_STORE_FILE`, `ATHENA_SIGNING_STORE_PASSWORD`, `ATHENA_SIGNING_KEY_ALIAS` en `ATHENA_SIGNING_KEY_PASSWORD`. Houd de keystore privé en gebruik voor updates exact dezelfde signing key als voor bestaande installaties. Een mislukte build, ongetekende APK of mislukte GitHub-upload verhoogt het buildnummer niet.

De app controleert bij het starten op updates. Android vraagt na het downloaden nog om de eigen installatiebevestiging; een gewone app mag een sideload-installatie niet stil uitvoeren.
