package com.aniko.player

/**
 * `true` только на устройстве, которое Android перевело в телевизионный UI mode.
 *
 * Это платформенный признак форм-фактора, а не проверка ширины окна: телевизор получает
 * D-pad/10-foot UI даже при одинаковом с Desktop размере, а телефон в landscape его не получает.
 */
expect fun isAndroidTv(): Boolean
