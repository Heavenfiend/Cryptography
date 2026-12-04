@file:JvmName("Lab4Main")

import java.io.DataInputStream
import java.io.DataOutputStream
import java.math.BigInteger
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

// максимальное время ожидания в миллисекундах
private const val TIMEOUT_MS = 15_000

// определяем режим работы программы по аргументам запуска
// без аргументов демонстрируем оба пункта лабораторной
fun main(args: Array<String>) {
    when {
        args.isEmpty() -> {
            demonstrateRoots()
            demonstrateExchange()
        }
        args.size == 2 && args[0] == "roots" -> {
            val n = args[1].toInt()
            val roots = PrimitiveRoots.findAll(n)
            roots.sort()
            println("n = $n, корней: ${roots.size}")
            println(if (roots.isEmpty()) "Первообразных корней нет" else roots.joinToString(", "))
        }
        args.size == 1 && args[0] == "dh" -> demonstrateExchange()
        args.size == 1 && args[0] == "bob" -> runBob()
        args.size == 2 && args[0] == "alice" -> runAlice(args[1].toInt())
        else -> error("Параметры запуска: roots <n> или dh")
    }
}

// находим первообразные корни для всех модулей от 2 до 100000
// записываем количество найденных корней в csv-файл
private fun demonstrateRoots() {
    val report = Path.of("demo-results", "primitive-roots.csv")
    Files.createDirectories(report.parent)
    var totalRoots = 0L
    var moduliWithRoots = 0

    println("1. Первообразные корни для n от 2 до 100000")

    Files.newBufferedWriter(report).use { writer ->
        writer.write("n;roots_count\n")

        for (n in 2..100_000) {
            val roots = PrimitiveRoots.findAll(n)
            totalRoots += roots.size

            if (roots.isNotEmpty()) moduliWithRoots++

            writer.write("$n;${roots.size}\n")

            if (n == 2 || n == 4 || n == 8 || n == 9 || n == 14 || n == 17) {
                roots.sort()
                val values = if (roots.isEmpty()) "нет" else roots.joinToString(", ")
                println("n = $n: $values")
            }
        }
    }

    println("Модулей с корнями: $moduliWithRoots, корней всего: $totalRoots")
    println("Отчёт по всем модулям: ${report.toAbsolutePath()}")
}

// запускаем Алису и Боба как два отдельных процесса
// ожидаем завершения обмена и проверяем успешность их работы
private fun demonstrateExchange() {
    println("\n2. Диффи–Хеллман между двумя процессами на localhost")

    val bob = startProcess("bob")

    try {
        bob.inputStream.bufferedReader(Charsets.UTF_8).use { bobOutput ->
            val port = bobOutput.readLine()?.toIntOrNull()
                ?: error("Боб не запустил сервер")

            val alice = startProcess("alice", port.toString())

            try {
                println("Алиса: PID ${alice.pid()}, Боб: PID ${bob.pid()}")

                check(alice.waitFor(TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)) {
                    "Истекло время ожидания Алисы"
                }

                check(bob.waitFor(TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)) {
                    "Истекло время ожидания Боба"
                }

                check(alice.exitValue() == 0 && bob.exitValue() == 0) {
                    "Не удалось выполнить обмен"
                }

                alice.inputStream.bufferedReader(Charsets.UTF_8).use {
                    print(it.readText())
                }

                print(bobOutput.readText())
                println("Оба процесса подтвердили ключи DES и Rijndael")

            } finally {
                if (alice.isAlive) alice.destroyForcibly()
            }
        }
    } finally {
        if (bob.isAlive) bob.destroyForcibly()
    }
}

// запускаем новый процесс java с отдельной виртуальной машиной
// передаём ему аргументы для определения роли участника
private fun startProcess(vararg args: String): Process {
    val bin = Path.of(System.getProperty("java.home"), "bin")
    val windowsJava = bin.resolve("java.exe")
    val java = if (Files.isRegularFile(windowsJava)) windowsJava else bin.resolve("java")

    return ProcessBuilder(
        java.toString(), "-Dfile.encoding=UTF-8", "-cp",
        System.getProperty("java.class.path"), "Lab4Main", *args
    ).redirectError(ProcessBuilder.Redirect.INHERIT).start()
}

// Боб создаёт tcp-сервер на локальном компьютере
// сообщает основному процессу номер порта и ожидает подключения Алисы
private fun runBob() {
    ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
        server.soTimeout = TIMEOUT_MS

        printToLauncher(server.localPort.toString())

        server.accept().use { socket ->
            exchange(socket, alice = false)
        }
    }
}

// Алиса подключается к серверу Боба по полученному порту
// после подключения начинает обмен по протоколу Диффи — Хеллмана
private fun runAlice(port: Int) {
    Socket().use { socket ->
        socket.connect(
            InetSocketAddress(InetAddress.getLoopbackAddress(), port),
            TIMEOUT_MS
        )

        exchange(socket, alice = true)
    }
}

// выполняем протокол Диффи — Хеллмана между двумя участниками
// каждый участник самостоятельно вычисляет общий секрет и ключи шифрования
private fun exchange(socket: Socket, alice: Boolean) {

    // устанавливаем максимальное время ожидания данных
    socket.soTimeout = TIMEOUT_MS

    // создаём потоки для получения и отправки данных через tcp
    val input = DataInputStream(socket.getInputStream())
    val output = DataOutputStream(socket.getOutputStream())

    // генерируем собственное секретное число a или b
    val privateValue = DiffieHellman.newPrivateValue()

    // вычисляем открытое значение A = g^a mod p или B = g^b mod p
    // преобразуем его в массив из 256 байт для отправки
    val publicBytes = DiffieHellman.encode(
        DiffieHellman.publicValue(privateValue)
    )

    // отправляем своё открытое значение другому участнику
    // секретное число при этом остаётся внутри процесса
    output.write(publicBytes)
    output.flush()

    // получаем открытое значение другого участника
    // ожидаем получения всех 256 байт
    val peerBytes = ByteArray(DiffieHellman.publicSize)
    input.readFully(peerBytes)

    // преобразуем полученные байты в положительное большое число
    // вычисляем общий секрет K = B^a mod p или K = A^b mod p
    val secret = DiffieHellman.sharedSecret(
        BigInteger(1, peerBytes),
        privateValue
    )

    // получаем из общего секрета ключ des размером 8 байт
    // дополнительно учитываем биты нечётной чётности
    val des = DesCipher()
    des.setKey(DiffieHellman.desKey(secret))

    // получаем из общего секрета ключ rijndael размером 16 байт
    val rijndael = RijndaelCipher()
    rijndael.setKey(DiffieHellman.rijndaelKey(secret))

    // определяем собственное сообщение и ожидаемое сообщение собеседника
    val ownMessage = if (alice) "Alice->Bob" else "Bob->Alice"
    val peerMessage = if (alice) "Bob->Alice" else "Alice->Bob"

    // проверяем полученные ключи через обмен зашифрованными блоками
    // каждый участник шифрует своё сообщение и расшифровывает чужое
    verifyCipher(des, input, output, ownMessage, peerMessage)
    verifyCipher(rijndael, input, output, ownMessage, peerMessage)

    // если обе проверки прошли успешно, сообщаем об этом основному процессу
    val name = if (alice) "Алиса" else "Боб"
    printToLauncher("$name: расшифровал блоки собеседника с ключами DES и Rijndael")
}

// передаём текст основному процессу через стандартный поток вывода
// используем кодировку utf-8
private fun printToLauncher(text: String) {
    System.out.write((text + "\n").encodeToByteArray())
    System.out.flush()
}

// отправляем зашифрованный блок и принимаем блок другого участника
// проверяем, что после расшифрования получили ожидаемое сообщение
private fun verifyCipher(
    cipher: SymmetricCipher,
    input: DataInputStream,
    output: DataOutputStream,
    ownMessage: String,
    peerMessage: String
) {
    output.write(
        cipher.encrypt(ownMessage.encodeToByteArray().copyOf(cipher.blockSize))
    )
    output.flush()

    val incoming = ByteArray(cipher.blockSize)
    input.readFully(incoming)

    val expected = peerMessage.encodeToByteArray().copyOf(cipher.blockSize)

    check(cipher.decrypt(incoming).contentEquals(expected)) {
        "Контрольный блок не совпал"
    }
}