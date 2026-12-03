import java.math.BigInteger

object Lab4Checks {
    @JvmStatic
    fun main(args: Array<String>) {
        checkRoots()
        println("Первообразные корни: полный диапазон и проверка малых модулей по определению")
        checkExchange()
        println("Диффи–Хеллман: контрольный пример, совпадение ключей и проверка открытых значений")
        checkCiphers()
        println("DES и Rijndael: контрольные примеры совпали")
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
        val desKey = DiffieHellman.desKey(aliceSecret)
        val rijndaelKey = DiffieHellman.rijndaelKey(aliceSecret)
        check(desKey.size == 8 && rijndaelKey.size == 16)
        check(desKey.contentEquals(DiffieHellman.desKey(bobSecret)))
        check(rijndaelKey.contentEquals(DiffieHellman.rijndaelKey(bobSecret)))
        check(desKey.all { Integer.bitCount(it.toInt() and 0xFF) % 2 == 1 })
        val sampleSecret = BigInteger("F0123456789ABCDEF0000102030405060708090A0B0C0D0E0F", 16)
        check(DiffieHellman.desKey(sampleSecret).contentEquals(hex("133457799BBCDFF1")))
        check(DiffieHellman.rijndaelKey(sampleSecret).contentEquals(hex("000102030405060708090A0B0C0D0E0F")))
        expectInvalid { DiffieHellman.sharedSecret(BigInteger.ONE, alicePrivate) }
        expectInvalid { DiffieHellman.sharedSecret(DiffieHellman.modulus - BigInteger.ONE, alicePrivate) }
        expectInvalid { DiffieHellman.sharedSecret(DiffieHellman.modulus - BigInteger.TWO, alicePrivate) }
    }

    private fun checkCiphers() {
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
