object PrimitiveRoots {
    fun findAll(n: Int): IntArray {
        require(n >= 2) { "Модуль должен быть не меньше 2" }

        val factors = primeDivisors(n)
        // корни существуют для 2, 4, нечётной простой степени и её удвоения
        if (n != 2 && n != 4) {
            if (n % 4 == 0) return IntArray(0)
            val oddFactors = if (n % 2 == 0) factors.size - 1 else factors.size
            if (oddFactors != 1) return IntArray(0)
        }

        val order = totient(n, factors)
        val orderFactors = primeDivisors(order)
        val generator = findGenerator(n, order, orderFactors)
        val roots = IntArray(totient(order, orderFactors))

        // показатель не подходит, если у него есть общий простой делитель с порядком
        val hasCommonFactor = BooleanArray(order + 1)
        for (prime in orderFactors) {
            for (multiple in prime..order step prime) hasCommonFactor[multiple] = true
        }

        var power = 1
        var index = 0
        for (exponent in 1..order) {
            power = (power.toLong() * generator % n).toInt()
            if (!hasCommonFactor[exponent]) roots[index++] = power
        }
        check(index == roots.size) { "Неверное количество корней для n = $n" }
        return roots
    }

    private fun findGenerator(n: Int, order: Int, orderFactors: List<Int>): Int {
        for (candidate in 1 until n) {
            if (modPow(candidate, order, n) != 1) continue
            var isGenerator = true
            for (prime in orderFactors) {
                if (modPow(candidate, order / prime, n) == 1) {
                    isGenerator = false
                    break
                }
            }
            if (isGenerator) return candidate
        }
        error("Для модуля $n ожидался первообразный корень")
    }

    private fun primeDivisors(number: Int): List<Int> {
        val factors = ArrayList<Int>()
        var remaining = number
        var divisor = 2
        while (divisor <= remaining / divisor) {
            if (remaining % divisor == 0) {
                factors.add(divisor)
                while (remaining % divisor == 0) remaining /= divisor
            }
            divisor = if (divisor == 2) 3 else divisor + 2
        }
        if (remaining > 1) factors.add(remaining)
        return factors
    }

    private fun totient(number: Int, primeDivisors: List<Int>): Int {
        var result = number
        for (prime in primeDivisors) result -= result / prime
        return result
    }

    private fun modPow(base: Int, exponent: Int, modulus: Int): Int {
        var result = 1L
        var power = base.toLong()
        var remaining = exponent
        while (remaining > 0) {
            if (remaining % 2 == 1) result = result * power % modulus
            power = power * power % modulus
            remaining /= 2
        }
        return result.toInt()
    }
}
