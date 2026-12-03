package com.aliasmaker.alias

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.graphics.drawable.Drawable
import com.android.apksig.ApkSigner
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object AliasBuilder {
    const val STUB_PREFIX = "com.aliasmaker.stub."
    private const val TEMPLATE_PACKAGE = "com.aliasmaker.stub.template"
    private const val TEMPLATE_LABEL = "LABELPLACEHOLDER"
    private const val TEMPLATE_TARGET = "TARGETPLACEHOLDER"
    private const val KEY_PASSWORD = "aliasmaker"

    fun build(context: Context, label: String, targetPackage: String, icon: Drawable, badge: Boolean): Pair<String, File> {
        val packageName = STUB_PREFIX + "a" + System.currentTimeMillis().toString(36)
        val iconPng = IconRenderer.toPng(IconRenderer.render(icon, badge))
        val unsigned = File(context.cacheDir, "$packageName-unsigned.apk")
        val signed = File(context.cacheDir, "$packageName.apk")

        ZipInputStream(context.assets.open("stub-template.apk")).use { zin ->
            ZipOutputStream(FileOutputStream(unsigned)).use { zout ->
                var e = zin.nextEntry
                while (e != null) {
                    val name = e.name
                    if (!name.startsWith("META-INF/") && !e.isDirectory) {
                        var data = zin.readBytes()
                        if (name == "AndroidManifest.xml") {
                            data = AxmlPatcher.replaceStrings(
                                data,
                                mapOf(
                                    TEMPLATE_PACKAGE to packageName,
                                    TEMPLATE_LABEL to label,
                                    TEMPLATE_TARGET to targetPackage,
                                ),
                            )
                        } else if (name.startsWith("res/") && name.endsWith(".png")) {
                            data = iconPng
                        }
                        zout.putNextEntry(ZipEntry(name))
                        zout.write(data)
                        zout.closeEntry()
                    }
                    e = zin.nextEntry
                }
            }
        }
        sign(context, unsigned, signed)
        unsigned.delete()
        return packageName to signed
    }

    private fun sign(context: Context, input: File, output: File) {
        val ks = KeyStore.getInstance("PKCS12")
        context.assets.open("alias.p12").use { ks.load(it, KEY_PASSWORD.toCharArray()) }
        val key = ks.getKey("alias", KEY_PASSWORD.toCharArray()) as PrivateKey
        val cert = ks.getCertificate("alias") as X509Certificate
        val cfg = ApkSigner.SignerConfig.Builder("alias", key, listOf(cert)).build()
        ApkSigner.Builder(listOf(cfg))
            .setInputApk(input)
            .setOutputApk(output)
            .setMinSdkVersion(26)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .build()
            .sign()
    }

    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("alias.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val pi = PendingIntent.getBroadcast(
                context, id,
                Intent(context, InstallReceiver::class.java).setPackage(context.packageName),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            session.commit(pi.intentSender)
        }
    }
}
