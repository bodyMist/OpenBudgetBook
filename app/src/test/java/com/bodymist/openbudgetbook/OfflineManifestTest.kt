package com.bodymist.openbudgetbook

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test

class OfflineManifestTest {
    @Test fun onlyBiometricPermissionIsRequestedAndAutomaticBackupIsDisabled() {
        val manifest = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))
        val android = "http://schemas.android.com/apk/res/android"
        val nodes = manifest.getElementsByTagName("uses-permission")
        val permissions = (0 until nodes.length).map {
            nodes.item(it).attributes.getNamedItemNS(android, "name").nodeValue
        }
        assertEquals(listOf("android.permission.USE_BIOMETRIC"), permissions)
        val app = manifest.getElementsByTagName("application").item(0)
        assertEquals("false", app.attributes.getNamedItemNS(android, "allowBackup").nodeValue)
    }
}
