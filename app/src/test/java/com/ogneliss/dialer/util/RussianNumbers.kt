package com.ogneliss.dialer.util

import org.junit.rules.ExternalResource

/**
 * Страна номеров в тесте — Россия, после теста — как была (2.12.4).
 *
 * Страна в [PhoneFormatter] одна на процесс, и её ставит запуск приложения (OgnelissApp, по SIM).
 * Тест, который шёл после такого запуска, разбирал «8 900…» как американский номер и падал —
 * то есть результат зависел от порядка тестов. Нужно всем, кто проверяет номера без «+7».
 */
class RussianNumbers : ExternalResource() {
    private var before = PhoneFormatter.defaultRegion
    override fun before() { before = PhoneFormatter.defaultRegion; PhoneFormatter.setDefaultRegion("RU") }
    override fun after() = PhoneFormatter.setDefaultRegion(before)
}
