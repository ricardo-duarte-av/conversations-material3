package eu.siacs.conversations.crypto.ox

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.bouncycastle.openpgp.api.OpenPGPCertificate
import org.bouncycastle.openpgp.api.OpenPGPKey
import org.pgpainless.PGPainless
import org.pgpainless.decryption_verification.ConsumerOptions
import org.pgpainless.encryption_signing.EncryptionOptions
import org.pgpainless.encryption_signing.ProducerOptions
import org.pgpainless.encryption_signing.SigningOptions
import org.pgpainless.key.OpenPgpFingerprint
import org.pgpainless.key.protection.SecretKeyRingProtector
import org.pgpainless.util.Passphrase
import java.security.SecureRandom

/** XEP-0373 OpenPGP operations on PGPainless: keys, sign+encrypt and decrypt+verify. */
object OxCrypto {

    private val api: PGPainless
        get() = PGPainless.getInstance()

    /** A fresh Ed25519/X25519 key for "xmpp:[address]", unprotected (it never leaves the device unencrypted). */
    @JvmStatic
    fun generate(address: String): OpenPGPKey = PGPainless.generateKeyRing().modernKeyRing("xmpp:$address")

    @JvmStatic
    fun encode(certificate: OpenPGPCertificate): ByteArray = certificate.encoded

    @JvmStatic
    fun parseKey(bytes: ByteArray): OpenPGPKey = api.readKey().parseKey(bytes)

    @JvmStatic
    fun parseCertificate(bytes: ByteArray): OpenPGPCertificate = api.readKey().parseCertificate(bytes)

    @JvmStatic
    fun certificate(key: OpenPGPKey): OpenPGPCertificate = key.toCertificate()

    /** Upper case hex v4 fingerprint, as used in XEP-0373 node names. */
    @JvmStatic
    fun fingerprint(certificate: OpenPGPCertificate): String = OpenPgpFingerprint.of(certificate).toString().uppercase()

    /** Signs with [key] and encrypts for [recipients] and ourselves; binary, not armored. */
    @JvmStatic
    fun signAndEncrypt(plaintext: ByteArray, key: OpenPGPKey, recipients: Collection<OpenPGPCertificate>): ByteArray {
        val encryption = EncryptionOptions.encryptCommunications(api)
        recipients.forEach { encryption.addRecipient(it) }
        encryption.addRecipient(key.toCertificate())
        val signing = SigningOptions.get(api).addInlineSignature(SecretKeyRingProtector.unprotectedKeys(), key)
        val out = ByteArrayOutputStream()
        api.generateMessage()
            .onOutputStream(out)
            .withOptions(ProducerOptions.signAndEncrypt(encryption, signing).setAsciiArmor(false))
            .use { it.write(plaintext) }
        return out.toByteArray()
    }

    /** Our secret key, for a backup. */
    @JvmStatic
    fun encodeSecret(key: OpenPGPKey): ByteArray = key.encoded

    private const val BACKUP_ALPHABET = "123456789ABCDEFGHIJKLMNPQRSTUVWXYZ"

    /** A XEP-0373 backup code: 24 characters in six dash-separated groups of four. */
    @JvmStatic
    fun newBackupCode(): String {
        val random = SecureRandom()
        return (0 until 6).joinToString("-") { (0 until 4).map { BACKUP_ALPHABET[random.nextInt(BACKUP_ALPHABET.length)] }.joinToString("") }
    }

    /** The canonical form of a backup code the user typed: upper case, grouped by four. */
    @JvmStatic
    fun normalizeBackupCode(input: String): String =
        input.uppercase().filter { it.isLetterOrDigit() }.chunked(4).joinToString("-")

    /** Symmetric (SKESK) encryption with [passphrase], as XEP-0373 secret key backups use. */
    @JvmStatic
    fun encryptWithPassphrase(plaintext: ByteArray, passphrase: String): ByteArray {
        val encryption = EncryptionOptions.encryptDataAtRest(api).addMessagePassphrase(Passphrase.fromPassword(passphrase))
        val out = ByteArrayOutputStream()
        api.generateMessage()
            .onOutputStream(out)
            .withOptions(ProducerOptions.encrypt(encryption).setAsciiArmor(false))
            .use { it.write(plaintext) }
        return out.toByteArray()
    }

    @JvmStatic
    fun decryptWithPassphrase(message: ByteArray, passphrase: String): ByteArray {
        val options = ConsumerOptions.get(api).addMessagePassphrase(Passphrase.fromPassword(passphrase))
        val stream = api.processMessage().onInputStream(ByteArrayInputStream(message)).withOptions(options)
        return stream.use { it.readBytes() }
    }

    /** Plaintext of an OX message, and whether one of [senders] signed it. */
    class Opened(val plaintext: ByteArray, val verified: Boolean)

    @JvmStatic
    fun decryptAndVerify(message: ByteArray, key: OpenPGPKey, senders: Collection<OpenPGPCertificate>): Opened {
        val options = ConsumerOptions.get(api).addDecryptionKey(key)
        senders.forEach { options.addVerificationCert(it) }
        val stream = api.processMessage().onInputStream(ByteArrayInputStream(message)).withOptions(options)
        val plaintext = stream.use { it.readBytes() }
        val metadata = stream.metadata
        return Opened(plaintext, senders.any { metadata.isVerifiedSignedBy(it) })
    }
}
