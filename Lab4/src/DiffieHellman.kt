import java.math.BigInteger
import java.security.SecureRandom

object DiffieHellman {

    // безопасное простое число p размером 2048 бит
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

    // генератор g подгруппы простого порядка q
    val generator = BigInteger.TWO

    // вычисляем порядок подгруппы q = (p - 1) / 2
    val order = (modulus - BigInteger.ONE).shiftRight(1)

    // вычисляем размер представления числа в байтах — 256 байт
    val publicSize = (modulus.bitLength() + 7) / 8

    // криптографически стойкий генератор случайных чисел
    private val random = SecureRandom()

    // генерируем секретное число участника a или b
    fun newPrivateValue(): BigInteger {
        var value: BigInteger

        // генерируем случайное число до попадания в диапазон от 2 до q - 1
        do {
            value = BigInteger(order.bitLength(), random)
        } while (value < BigInteger.TWO || value >= order)

        return value
    }

    // вычисляем открытое значение участника
    // A = g^a mod p или B = g^b mod p
    fun publicValue(privateValue: BigInteger): BigInteger {
        return modPow(generator, privateValue, modulus)
    }

    // вычисляем общий секрет на основе открытого значения другого участника
    fun sharedSecret(
        peerPublic: BigInteger,
        privateValue: BigInteger
    ): BigInteger {

        // проверяем допустимый диапазон полученного открытого значения
        // исключаем значения 0, 1 и p - 1
        require(
            peerPublic >= BigInteger.TWO &&
                    peerPublic <= modulus - BigInteger.TWO
        ) {
            "Открытое значение вне диапазона группы"
        }

        // проверяем принадлежность открытого значения подгруппе порядка q
        // полученное значение в степени q должно давать единицу по модулю p
        require(modPow(peerPublic, order, modulus) == BigInteger.ONE) {
            "Открытое значение не принадлежит подгруппе"
        }

        // вычисляем общий секрет K = B^a mod p или K = A^b mod p
        return modPow(peerPublic, privateValue, modulus)
    }

    // быстрое возведение в степень по модулю для больших чисел
    fun modPow(
        base: BigInteger,
        exponent: BigInteger,
        modulus: BigInteger
    ): BigInteger {

        // проверяем, что показатель неотрицательный, а модуль положительный
        require(exponent.signum() >= 0 && modulus.signum() > 0)

        var result = BigInteger.ONE.mod(modulus)
        var power = base.mod(modulus)
        var remaining = exponent

        // раскладываем показатель на степени двойки
        while (remaining.signum() > 0) {

            // если младший бит показателя равен единице, учитываем степень
            if (remaining.testBit(0))
                result = (result * power).mod(modulus)

            // получаем следующую степень основания возведением в квадрат
            power = (power * power).mod(modulus)

            // переходим к следующему двоичному разряду
            remaining = remaining.shiftRight(1)
        }

        return result
    }

    // преобразуем большое число в массив фиксированного размера 256 байт
    fun encode(value: BigInteger): ByteArray {

        // проверяем, что число находится в диапазоне от 0 до p - 1
        require(value.signum() >= 0 && value < modulus)

        // преобразуем большое число в массив байтов
        val bytes = value.toByteArray()

        // пропускаем дополнительный знаковый байт, если он присутствует
        // и увеличивает размер массива до 257 байт
        val start = if (bytes.size > publicSize) 1 else 0
        val length = bytes.size - start

        // создаём массив из 256 байт, заполненный нулями
        val fixed = ByteArray(publicSize)

        // записываем число в правую часть массива
        // недостающие байты слева остаются нулевыми
        bytes.copyInto(fixed, publicSize - length, start)

        return fixed
    }

    // получаем ключ des из общего секрета
    fun desKey(secret: BigInteger): ByteArray {

        // берём 8 байтов перед последними 16 байтами общего секрета
        // индексы с 232 по 239 включительно
        val key = encode(secret).copyOfRange(
            publicSize - 24,
            publicSize - 16
        )

        // устанавливаем нечётную чётность каждого байта ключа des
        for (i in key.indices) {

            // обнуляем младший бит, предназначенный для проверки чётности
            val bits = key[i].toInt() and 0xFE

            // устанавливаем младший бит так, чтобы количество единиц
            // в каждом байте было нечётным
            key[i] = (bits or ((Integer.bitCount(bits) + 1) and 1)).toByte()
        }

        return key
    }

    // получаем 128-битный ключ rijndael из общего секрета
    fun rijndaelKey(secret: BigInteger): ByteArray {

        // берём последние 16 байтов общего секрета
        // индексы с 240 по 255 включительно
        return encode(secret).copyOfRange(
            publicSize - 16,
            publicSize
        )
    }
}