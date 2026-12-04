object PrimitiveRoots {

    // находим все первообразные корни по модулю n
    fun findAll(n: Int): IntArray {
        require(n >= 2) { "Модуль должен быть не меньше 2" }

        // находим все различные простые делители модуля
        val factors = primeDivisors(n)

        // проверяем условие существования первообразных корней
        // n = 2, 4, p^k или 2 * p^k, где p — нечётное простое число
        if (n != 2 && n != 4) {
            // исключаем числа, кратные четырём
            if (n % 4 == 0) return IntArray(0)

            // определяем количество различных нечётных простых делителей
            val oddFactors = if (n % 2 == 0) factors.size - 1 else factors.size

            // должен быть ровно один нечётный простой делитель
            if (oddFactors != 1) return IntArray(0)
        }

        // вычисляем порядок мультипликативной группы φ(n)
        val order = totient(n, factors)

        // находим простые делители порядка группы
        val orderFactors = primeDivisors(order)

        // находим первый первообразный корень по критерию
        val generator = findGenerator(n, order, orderFactors)

        // создаём массив размером φ(φ(n))
        val roots = IntArray(totient(order, orderFactors))

        // отмечаем показатели степени, не взаимно простые с порядком группы
        val hasCommonFactor = BooleanArray(order + 1)

        for (prime in orderFactors) {
            for (multiple in prime..order step prime)
                hasCommonFactor[multiple] = true
        }

        var power = 1
        var index = 0

        // перебираем показатели от 1 до φ(n) включительно
        for (exponent in 1..order) {

            // получаем следующую степень генератора из предыдущей
            power = (power.toLong() * generator % n).toInt()

            // сохраняем корень, если показатель взаимно прост с φ(n)
            if (!hasCommonFactor[exponent]) roots[index++] = power
        }

        // проверяем, что количество найденных корней равно φ(φ(n))
        check(index == roots.size) { "Неверное количество корней для n = $n" }

        return roots
    }

    // находим первый первообразный корень по модулю n
    private fun findGenerator(
        n: Int,
        order: Int,
        orderFactors: List<Int>
    ): Int {

        // перебираем кандидатов от 1 до n - 1
        for (candidate in 1 until n) {

            // проверяем первое условие: g^φ(n) = 1 по модулю n
            if (modPow(candidate, order, n) != 1) continue

            var isGenerator = true

            // проверяем второе условие для каждого простого делителя q
            // g^(φ(n)/q) не должно быть равно 1 по модулю n
            for (prime in orderFactors) {
                if (modPow(candidate, order / prime, n) == 1) {
                    isGenerator = false
                    break
                }
            }

            // если оба условия выполнены, возвращаем генератор
            if (isGenerator) return candidate
        }

        error("Для модуля $n ожидался первообразный корень")
    }

    // находим все различные простые делители числа
    private fun primeDivisors(number: Int): List<Int> {
        val factors = ArrayList<Int>()
        var remaining = number
        var divisor = 2

        // перебираем делители до квадратного корня оставшегося числа
        while (divisor <= remaining / divisor) {
            if (remaining % divisor == 0) {

                // добавляем найденный простой делитель
                factors.add(divisor)

                // удаляем все его степени из числа
                while (remaining % divisor == 0) remaining /= divisor
            }

            // после двойки проверяем только нечётные числа
            divisor = if (divisor == 2) 3 else divisor + 2
        }

        // если осталось число больше единицы, оно простое
        if (remaining > 1) factors.add(remaining)

        return factors
    }

    // вычисляем функцию Эйлера по формуле произведения
    // φ(n) = n * произведение (1 - 1/p)
    private fun totient(number: Int, primeDivisors: List<Int>): Int {
        var result = number

        // для каждого простого делителя умножаем результат на (1 - 1/p)
        for (prime in primeDivisors) result -= result / prime

        return result
    }

    // быстрое возведение в степень по модулю
    private fun modPow(base: Int, exponent: Int, modulus: Int): Int {
        var result = 1L
        var power = base.toLong()
        var remaining = exponent

        // раскладываем показатель на степени двойки
        while (remaining > 0) {

            // если текущий двоичный разряд равен единице, учитываем степень
            if (remaining % 2 == 1) result = result * power % modulus

            // получаем следующую степень двойки возведением в квадрат
            power = power * power % modulus

            // переходим к следующему двоичному разряду
            remaining /= 2
        }

        return result.toInt()
    }
}