package application.utils

fun String.cleanDouble(): Double {
    return this.replace("\"", "").trim().toDouble()
}