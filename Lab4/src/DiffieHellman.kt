import java.math.BigInteger
import java.security.SecureRandom

object DiffieHellman {
    // параметры группы ffdhe2048 из приложения a.1 rfc 7919
    val modulus = BigInteger(
        "FFFFFFFFFFFFFFFFADF85458A2BB4A9AAFDC5620273D3CF1" +
            "D8B9C583CE2D3695A9E13641146433FBCC939DCE249B3EF9" +
            "7D2FE363630C75D8F681B202AEC4617AD3DF1ED5D5FD6561" +
            "2433F51F5F066ED0856365553DED1AF3B557135E7F57C935" +
            "984F0C70E0E68B77E2A689DAF3EFE8721DF158A136ADE735" +
            "30ACCA4F483A797ABC0AB182B324FB61D108A94BB2C8E3FB" +
            "B96ADAB760D7F4681D4F42A3DE394DF4AE56EDE76372BB19" +
            "0B07A7C8EE0A6D709E02FCE1CDF7E2ECC03404CD28342F61" +
            "9172FE9CE98583FF8E4F1232EEF28183C3FE3B1B4C6FAD73" +
            "3BB5FCBC2EC22005C58EF1837D1683B2C6F34A26C1B2EFFA" +
            "886B423861285C97FFFFFFFFFFFFFFFF",
        16
    )
    val generator = BigInteger.TWO
    val order = (modulus - BigInteger.ONE).shiftRight(1)
    val publicSize = (modulus.bitLength() + 7) / 8
    private val random = SecureRandom()

    fun newPrivateValue(): BigInteger {
        var value: BigInteger
        do {
            value = BigInteger(order.bitLength(), random)
        } while (value < BigInteger.TWO || value >= order)
        return value
    }

    fun publicValue(privateValue: BigInteger): BigInteger {
        return modPow(generator, privateValue, modulus)
    }

    fun sharedSecret(peerPublic: BigInteger, privateValue: BigInteger): BigInteger {
        require(peerPublic >= BigInteger.TWO && peerPublic <= modulus - BigInteger.TWO) {
            "Открытое значение вне диапазона группы"
        }
        require(modPow(peerPublic, order, modulus) == BigInteger.ONE) {
            "Открытое значение не принадлежит подгруппе"
        }
        return modPow(peerPublic, privateValue, modulus)
    }

    fun modPow(base: BigInteger, exponent: BigInteger, modulus: BigInteger): BigInteger {
        require(exponent.signum() >= 0 && modulus.signum() > 0)
        var result = BigInteger.ONE.mod(modulus)
        var power = base.mod(modulus)
        var remaining = exponent
        while (remaining.signum() > 0) {
            if (remaining.testBit(0)) result = (result * power).mod(modulus)
            power = (power * power).mod(modulus)
            remaining = remaining.shiftRight(1)
        }
        return result
    }

    fun encode(value: BigInteger): ByteArray {
        require(value.signum() >= 0 && value < modulus)
        val bytes = value.toByteArray()
        val start = if (bytes.size > publicSize) 1 else 0
        val length = bytes.size - start
        val fixed = ByteArray(publicSize)
        bytes.copyInto(fixed, publicSize - length, start)
        return fixed
    }

    fun deriveKey(secret: BigInteger, alicePublic: ByteArray, bobPublic: ByteArray, forDes: Boolean): ByteArray {
        val label = if (forDes) "Lab4/DES" else "Lab4/Rijndael-128"
        val keySize = if (forDes) 8 else 16
        // один шаг kdf: хешируем счётчик, секрет и параметры обмена
        val input = byteArrayOf(0, 0, 0, 1) + encode(secret) +
            label.encodeToByteArray() + alicePublic + bobPublic
        val key = Sha256.digest(input).copyOf(keySize)
        if (forDes) {
            // младший бит каждого байта des дополняет его до нечётной чётности
            for (i in key.indices) {
                val bits = key[i].toInt() and 0xFE
                key[i] = (bits or ((Integer.bitCount(bits) + 1) and 1)).toByte()
            }
        }
        return key
    }
}
