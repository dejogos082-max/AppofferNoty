package online.cysmk.buildmonitor

import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import java.util.jar.JarFile
import org.bouncycastle.cert.jcajce.JcaCertStore
import org.bouncycastle.cms.CMSProcessableByteArray
import org.bouncycastle.cms.CMSSignedDataGenerator
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Security
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import java.security.MessageDigest

internal object ArtifactSigner {
    private data class SigningMaterial(val key: PrivateKey, val chain: List<X509Certificate>)

    private fun material(jks: ByteArray, storePassword: String, alias: String, keyPassword: String): SigningMaterial {
        if (Security.getProvider("BC") == null) Security.addProvider(BouncyCastleProvider())
        val store = KeyStore.getInstance("JKS")
        store.load(ByteArrayInputStream(jks), storePassword.toCharArray())
        val key = store.getKey(alias, keyPassword.toCharArray()) as? PrivateKey
            ?: throw IllegalArgumentException("Alias não contém uma chave privada.")
        val chain = store.getCertificateChain(alias)?.map { it as X509Certificate }
            ?: throw IllegalArgumentException("O alias não possui cadeia de certificados.")
        if (chain.isEmpty()) throw IllegalArgumentException("Cadeia de certificados vazia.")
        return SigningMaterial(key, chain)
    }

    fun signApk(input: File, output: File, jks: ByteArray, storePassword: String, alias: String, keyPassword: String) {
        val m = material(jks, storePassword, alias, keyPassword)
        val signerConfig = ApkSigner.SignerConfig.Builder(alias, m.key, m.chain).build()
        ApkSigner.Builder(listOf(signerConfig))
            .setInputApk(input)
            .setOutputApk(output)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .setV4SigningEnabled(false)
            .build()
            .sign()
        if (!output.isFile || output.length() == 0L) throw IllegalStateException("ApkSigner não produziu arquivo.")
        val verification = ApkVerifier.Builder(output).build().verify()
        if (!verification.isVerified) {
            throw IllegalStateException("APK gerado, mas a verificação da assinatura falhou: ${verification.errors.joinToString("; ")}")
        }
    }

    fun signAab(input: File, output: File, jks: ByteArray, storePassword: String, alias: String, keyPassword: String) {
        val m = material(jks, storePassword, alias, keyPassword)
        val certificate = m.chain.first()
        val algorithm = when (certificate.publicKey.algorithm.uppercase()) {
            "RSA" -> "SHA256withRSA"
            "EC", "ECDSA" -> "SHA256withECDSA"
            "DSA" -> "SHA256withDSA"
            else -> throw IllegalArgumentException("Tipo de chave não suportado: ${certificate.publicKey.algorithm}")
        }
        val manifest = ByteArrayOutputStream()
        writeLine(manifest, "Manifest-Version: 1.0")
        writeLine(manifest, "Created-By: MK Build Monitor")
        writeLine(manifest, "")
        val manifestSections = ArrayList<Pair<String, ByteArray>>()
        ZipFile(input).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory || isSignatureEntry(entry.name)) continue
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest(zip.getInputStream(entry).use { it.readBytes() })
                val section = ByteArrayOutputStream()
                writeLine(section, "Name: ${entry.name}")
                writeLine(section, "SHA-256-Digest: ${Base64.getEncoder().encodeToString(digest)}")
                val sectionBytes = section.toByteArray()
                manifest.write(sectionBytes)
                writeLine(manifest, "")
                manifestSections.add(entry.name to sectionBytes)
            }
        }
        val manifestBytes = manifest.toByteArray()
        val sf = ByteArrayOutputStream()
        writeLine(sf, "Signature-Version: 1.0")
        writeLine(sf, "Created-By: MK Build Monitor")
        writeLine(sf, "SHA-256-Digest-Manifest: ${Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(manifestBytes))}")
        writeLine(sf, "")
        for ((name, section) in manifestSections) {
            writeLine(sf, "Name: $name")
            writeLine(sf, "SHA-256-Digest: ${Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(section))}")
            writeLine(sf, "")
        }
        val sfBytes = sf.toByteArray()
        val contentSigner = JcaContentSignerBuilder(algorithm).setProvider("BC").build(m.key)
        val digestProvider = JcaDigestCalculatorProviderBuilder().setProvider("BC").build()
        val generator = CMSSignedDataGenerator()
        generator.addSignerInfoGenerator(JcaSignerInfoGeneratorBuilder(digestProvider).build(contentSigner, certificate))
        generator.addCertificates(JcaCertStore(m.chain))
        val cms = generator.generate(CMSProcessableByteArray(sfBytes), false).encoded
        val blockExtension = when (certificate.publicKey.algorithm.uppercase()) {
            "EC", "ECDSA" -> "EC"
            "DSA" -> "DSA"
            else -> "RSA"
        }

        ZipFile(input).use { zip ->
            ZipOutputStream(output.outputStream()).use { out ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (isSignatureEntry(entry.name)) continue
                    out.putNextEntry(ZipEntry(entry.name))
                    zip.getInputStream(entry).use { it.copyTo(out) }
                    out.closeEntry()
                }
                writeZipEntry(out, "META-INF/MANIFEST.MF", manifestBytes)
                writeZipEntry(out, "META-INF/MKBUILD.SF", sfBytes)
                writeZipEntry(out, "META-INF/MKBUILD.$blockExtension", cms)
            }
        }
        if (!output.isFile || output.length() == 0L) throw IllegalStateException("Assinador AAB não produziu arquivo.")
        JarFile(output, true).use { jar ->
            val entries = jar.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory || entry.name.startsWith("META-INF/", true)) continue
                jar.getInputStream(entry).use { stream ->
                    val buffer = ByteArray(8192)
                    while (stream.read(buffer) != -1) { /* force JAR signature verification */ }
                }
                if (entry.certificates.isNullOrEmpty()) {
                    throw IllegalStateException("AAB não verificou assinatura para: ${entry.name}")
                }
            }
        }
    }

    private fun isSignatureEntry(name: String): Boolean {
        if (!name.startsWith("META-INF/", true)) return false
        val base = name.substringAfterLast('/').uppercase()
        return base == "MANIFEST.MF" || base.endsWith(".SF") || base.endsWith(".RSA") ||
            base.endsWith(".DSA") || base.endsWith(".EC") || base.startsWith("SIG-")
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
        zip.closeEntry()
    }

    private fun writeLine(out: OutputStream, line: String) {
        val bytes = line.toByteArray(StandardCharsets.UTF_8)
        var offset = 0
        var first = true
        while (offset < bytes.size) {
            val max = if (first) 70 else 69
            var end = minOf(offset + max, bytes.size)
            while (end > offset && end < bytes.size && (bytes[end].toInt() and 0xC0) == 0x80) end--
            if (end == offset) end = minOf(offset + max, bytes.size)
            if (!first) out.write(' '.code)
            out.write(bytes, offset, end - offset)
            out.write('\r'.code)
            out.write('\n'.code)
            offset = end
            first = false
        }
        if (bytes.isEmpty()) {
            out.write('\r'.code)
            out.write('\n'.code)
        }
    }
}
