import java.math.BigInteger

object Lab4Checks {
    @JvmStatic
    fun main(args: Array<String>) {
        checkRoots()
        println("Первообразные корни: полный диапазон и проверка малых модулей по определению")
        checkExchange()
        println("Диффи–Хеллман: контрольный пример, совпадение ключей и проверка открытых значений")
        checkCiphers()
        println("SHA-256, DES и Rijndael: контрольные примеры совпали")
    }

    private fun checkRoots() {
        for (n in 2..200) {
            val units = (1 until n).count { gcd(it, n) == 1 }
            val expected = ArrayList<Int>()
            for (candidate in 1 until n) {
                if (gcd(candidate, n) != 1) continue
                var order = 1
                var value = candidate
                while (value != 1) {
                    value = value * candidate % n
                    order++
                }
                if (order == units) expected.add(candidate)
            }
            check(PrimitiveRoots.findAll(n).sorted() == expected) { "Не совпали корни для n = $n" }
        }
        val totient = IntArray(100_001) { it }
        for (prime in 2..100_000) {
            if (totient[prime] == prime) {
                for (n in prime..100_000 step prime) totient[n] -= totient[n] / prime
            }
        }
        val hasRoots = BooleanArray(100_001)
        hasRoots[2] = true
        hasRoots[4] = true
        for (prime in 3..100_000 step 2) {
            if (totient[prime] != prime - 1) continue
            var power = prime.toLong()
            while (power <= 100_000) {
                hasRoots[power.toInt()] = true
                if (2 * power <= 100_000) hasRoots[(2 * power).toInt()] = true
                power *= prime
            }
        }
        for (n in 2..100_000) {
            val expected = if (hasRoots[n]) totient[totient[n]] else 0
            check(PrimitiveRoots.findAll(n).size == expected) { "Неверное количество корней для n = $n" }
        }
        expectInvalid { PrimitiveRoots.findAll(1) }
    }

    private fun gcd(left: Int, right: Int): Int {
        var a = left
        var b = right
        while (b != 0) {
            val remainder = a % b
            a = b
            b = remainder
        }
        return a
    }

    private fun checkExchange() {
        val p = BigInteger.valueOf(23)
        val g = BigInteger.valueOf(5)
        val a = BigInteger.valueOf(6)
        val b = BigInteger.valueOf(15)
        val publicA = DiffieHellman.modPow(g, a, p)
        val publicB = DiffieHellman.modPow(g, b, p)
        check(publicA == BigInteger.valueOf(8) && publicB == BigInteger.valueOf(19))
        check(DiffieHellman.modPow(publicB, a, p) == BigInteger.TWO)
        check(DiffieHellman.modPow(publicA, b, p) == BigInteger.TWO)

        check(DiffieHellman.modulus.bitLength() == 2048)
        val alicePrivate = DiffieHellman.newPrivateValue()
        val bobPrivate = DiffieHellman.newPrivateValue()
        val alice = DiffieHellman.publicValue(alicePrivate)
        val bob = DiffieHellman.publicValue(bobPrivate)
        val aliceSecret = DiffieHellman.sharedSecret(bob, alicePrivate)
        val bobSecret = DiffieHellman.sharedSecret(alice, bobPrivate)
        check(aliceSecret == bobSecret && aliceSecret > BigInteger.ONE)
        val aliceBytes = DiffieHellman.encode(alice)
        val bobBytes = DiffieHellman.encode(bob)
        check(aliceBytes.size == 256 && BigInteger(1, aliceBytes) == alice)
        check(bobBytes.size == 256 && BigInteger(1, bobBytes) == bob)
        val desKey = DiffieHellman.deriveKey(aliceSecret, aliceBytes, bobBytes, forDes = true)
        val rijndaelKey = DiffieHellman.deriveKey(aliceSecret, aliceBytes, bobBytes, forDes = false)
        check(desKey.size == 8 && rijndaelKey.size == 16)
        check(desKey.contentEquals(DiffieHellman.deriveKey(bobSecret, aliceBytes, bobBytes, forDes = true)))
        check(rijndaelKey.contentEquals(DiffieHellman.deriveKey(bobSecret, aliceBytes, bobBytes, forDes = false)))
        check(desKey.all { Integer.bitCount(it.toInt() and 0xFF) % 2 == 1 })
        expectInvalid { DiffieHellman.sharedSecret(BigInteger.ONE, alicePrivate) }
        expectInvalid { DiffieHellman.sharedSecret(DiffieHellman.modulus - BigInteger.ONE, alicePrivate) }
        expectInvalid { DiffieHellman.sharedSecret(DiffieHellman.modulus - BigInteger.TWO, alicePrivate) }
    }

    private fun checkCiphers() {
        val hashes = arrayOf(
            "" to "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            "abc" to "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            "abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq" to
                "248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1"
        )
        for ((message, expected) in hashes) {
            check(Sha256.digest(message.encodeToByteArray()).contentEquals(hex(expected)))
        }
        val des = DesCipher()
        des.setKey(hex("133457799BBCDFF1"))
        val desPlain = hex("0123456789ABCDEF")
        val desCipher = hex("85E813540F0AB405")
        check(des.encrypt(desPlain).contentEquals(desCipher))
        check(des.decrypt(desCipher).contentEquals(desPlain))

        val rijndael = RijndaelCipher()
        rijndael.setKey(ByteArray(16))
        val aesCipher = hex("66E94BD4EF8A2C3B884CFA59CA342B2E")
        check(rijndael.encrypt(ByteArray(16)).contentEquals(aesCipher))
        check(rijndael.decrypt(aesCipher).contentEquals(ByteArray(16)))
    }

    private fun hex(text: String): ByteArray =
        ByteArray(text.length / 2) { text.substring(2 * it, 2 * it + 2).toInt(16).toByte() }

    private fun expectInvalid(action: () -> Unit) {
        try {
            action()
        } catch (_: IllegalArgumentException) {
            return
        }
        error("Ожидалось исключение")
    }
}
