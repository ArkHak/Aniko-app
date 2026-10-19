package com.aniko.detekt.rules

import io.gitlab.arturbosch.detekt.api.CodeSmell
import io.gitlab.arturbosch.detekt.api.Config
import io.gitlab.arturbosch.detekt.api.Debt
import io.gitlab.arturbosch.detekt.api.Entity
import io.gitlab.arturbosch.detekt.api.Issue
import io.gitlab.arturbosch.detekt.api.Rule
import io.gitlab.arturbosch.detekt.api.Severity
import org.jetbrains.kotlin.psi.KtCallExpression

/**
 * P18.T6 (`docs/REELWAVE_PLAN.md`, Фаза 18): `clearAndSetSemantics` в `modifier` нажимаемого
 * Material-компонента (`IconButton(modifier = Modifier.clearAndSetSemantics { … })`) стирает
 * `OnClick`/`Role`/`ToggleableState` его собственного внутреннего `clickable`/`toggleable` —
 * пользовательский модификатор у M3-компонентов стоит СНАРУЖИ их внутренних модификаторов, а
 * `clearAndSetSemantics` очищает всё, что ниже по цепочке. Скринридер видит подпись, но нажать
 * узел не может (так было с ~20 кнопками и переключателями приложения).
 *
 * Чтобы задать подпись такому компоненту, нужен `Modifier.semantics { contentDescription = … }`
 * (сливается в тот же кликабельный узел, действия сохраняются). Верный приём для своих
 * `Box(...).clickable(...)` — `clickable` ДО `clearAndSetSemantics` в цепочке (см. `HeroBackButton`),
 * его правило не трогает: проверяются только вызовы компонентов из [CLICKABLE_COMPONENTS].
 *
 * Синтаксическая проверка (без типовой информации, как и [ForbiddenCyrillicStringLiteral]):
 * имя вызываемой функции + текст именованного аргумента `modifier`.
 */
class ClearedSemanticsOnClickable(config: Config) : Rule(config) {
    override val issue =
        Issue(
            id = javaClass.simpleName,
            severity = Severity.Defect,
            description =
                "clearAndSetSemantics в modifier нажимаемого компонента стирает его OnClick/Role — " +
                    "скринридер не сможет его нажать. Используйте Modifier.semantics { contentDescription = … }.",
            debt = Debt.FIVE_MINS,
        )

    override fun visitCallExpression(expression: KtCallExpression) {
        super.visitCallExpression(expression)
        val name = expression.calleeExpression?.text ?: return
        if (name !in CLICKABLE_COMPONENTS) return
        val modifier =
            expression.valueArguments.firstOrNull { it.getArgumentName()?.asName?.asString() == "modifier" }
                ?: return
        if (modifier.getArgumentExpression()?.text?.contains("clearAndSetSemantics") == true) {
            report(CodeSmell(issue, Entity.from(modifier), issue.description))
        }
    }

    private companion object {
        val CLICKABLE_COMPONENTS =
            setOf(
                "IconButton", "FilledIconButton", "FilledTonalIconButton", "OutlinedIconButton",
                "IconToggleButton", "FilledIconToggleButton", "Button", "TextButton", "OutlinedButton",
                "FilledTonalButton", "ElevatedButton", "Switch", "Checkbox", "TriStateCheckbox",
                "RadioButton", "FloatingActionButton", "SmallFloatingActionButton",
                "LargeFloatingActionButton", "ExtendedFloatingActionButton", "FilterChip",
                "ElevatedFilterChip", "AssistChip", "ElevatedAssistChip", "InputChip", "SuggestionChip",
                "ElevatedSuggestionChip", "Tab", "LeadingIconTab", "NavigationBarItem",
                "NavigationRailItem", "NavigationDrawerItem", "DropdownMenuItem", "Slider", "RangeSlider",
            )
    }
}
