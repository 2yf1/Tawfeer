package com.example.ui.viewmodel

import com.example.data.firebase.TawfeerRepository
import com.example.data.model.Budget
import com.example.data.model.DebtRecord
import com.example.data.model.JamiyaRecord
import com.example.data.model.ParserRule
import com.example.data.model.PreciousAsset
import com.example.data.model.SavingsGoal
import com.example.data.model.SharedJamiya
import com.example.data.model.SharedJamiyaMember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Handles secondary financial modules (budgets, savings goals, debts, jamiyas, precious assets, parser rules)
 * keeping TawfeerViewModel modular and concise.
 */
class ModulesCoordinator(
    private val repository: TawfeerRepository,
    private val scope: CoroutineScope,
    private val onBanner: (String) -> Unit
) {
    fun addBudget(budget: Budget) {
        scope.launch {
            repository.addBudget(budget)
                .onSuccess { onBanner("تم حفظ الميزانية") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر حفظ الميزانية") }
        }
    }

    fun deleteBudget(id: String) {
        scope.launch { repository.deleteBudget(id) }
    }

    fun addGoal(goal: SavingsGoal) {
        scope.launch {
            repository.addGoal(goal)
                .onSuccess { onBanner("تم إنشاء هدف الادخار") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر إنشاء الهدف") }
        }
    }

    fun contributeToGoal(goalId: String, amount: Double) {
        scope.launch {
            repository.contributeToGoal(goalId, amount)
                .onSuccess { onBanner("تمت إضافة الدفعة للهدف") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر تحديث الهدف") }
        }
    }

    fun deleteGoal(id: String) {
        scope.launch { repository.deleteGoal(id) }
    }

    fun addDebt(debt: DebtRecord) {
        scope.launch {
            repository.addDebt(debt)
                .onSuccess { onBanner("تم تسجيل الدين") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر التسجيل") }
        }
    }

    fun recordDebtPayment(debt: DebtRecord, payment: Double) {
        scope.launch {
            repository.recordDebtPayment(debt, payment)
                .onSuccess { onBanner("تم تسجيل السداد") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر تسجيل السداد") }
        }
    }

    fun deleteDebt(id: String) {
        scope.launch { repository.deleteDebt(id) }
    }

    fun addJamiya(jamiya: JamiyaRecord) {
        scope.launch {
            repository.addJamiya(jamiya)
                .onSuccess { onBanner("تمت إضافة الجمعية") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر إضافة الجمعية") }
        }
    }

    fun advanceJamiyaMonth(jamiya: JamiyaRecord, markPayout: Boolean? = null) {
        scope.launch {
            repository.advanceJamiyaMonth(jamiya, markPayout)
                .onSuccess { onBanner("تم تحديث شهر الجمعية") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر تحديث الجمعية") }
        }
    }

    fun deleteJamiya(id: String) {
        scope.launch { repository.deleteJamiya(id) }
    }

    fun addAsset(asset: PreciousAsset) {
        scope.launch {
            repository.addAsset(asset)
                .onSuccess { onBanner("تمت إضافة الأصل الثمين") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر إضافة الأصل") }
        }
    }

    fun deleteAsset(id: String) {
        scope.launch { repository.deleteAsset(id) }
    }

    // --- الجمعيات المشتركة ---
    fun createSharedJamiya(jamiya: SharedJamiya, members: List<SharedJamiyaMember>) {
        scope.launch {
            repository.createSharedJamiya(jamiya, members)
                .onSuccess { onBanner("تم إنشاء الجمعية المشتركة ومشاركتها مع الأعضاء") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر إنشاء الجمعية المشتركة") }
        }
    }

    fun addSharedJamiyaMember(jamiyaId: String, member: SharedJamiyaMember) {
        scope.launch {
            repository.addSharedJamiyaMember(jamiyaId, member)
                .onSuccess { onBanner("تمت إضافة العضو إلى الجمعية") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر إضافة العضو") }
        }
    }

    fun removeSharedJamiyaMember(jamiyaId: String, member: SharedJamiyaMember) {
        scope.launch {
            repository.removeSharedJamiyaMember(jamiyaId, member)
                .onSuccess { onBanner("تم حذف العضو من الجمعية") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر حذف العضو") }
        }
    }

    fun markSharedJamiyaMemberPaid(jamiyaId: String, member: SharedJamiyaMember) {
        scope.launch {
            repository.markSharedJamiyaMemberPaid(jamiyaId, member)
                .onSuccess { onBanner("تم تسجيل قسط ${member.name}") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر تسجيل القسط") }
        }
    }

    fun setSharedJamiyaPayout(jamiyaId: String, member: SharedJamiyaMember, received: Boolean) {
        scope.launch {
            repository.setSharedJamiyaPayoutReceived(jamiyaId, member, received)
                .onSuccess { onBanner(if (received) "تم تسجيل استلام ${member.name} للقبض" else "تم إلغاء استلام القبض") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر تحديث حالة القبض") }
        }
    }

    fun deleteSharedJamiya(jamiyaId: String) {
        scope.launch {
            repository.deleteSharedJamiya(jamiyaId)
                .onSuccess { onBanner("تم حذف الجمعية المشتركة") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر حذف الجمعية") }
        }
    }

    fun addParserRule(rule: ParserRule) {
        scope.launch {
            repository.addParserRule(rule)
                .onSuccess { onBanner("تم حفظ قاعدة التحليل") }
                .onFailure { onBanner(it.localizedMessage ?: "تعذر حفظ القاعدة") }
        }
    }

    fun toggleParserRule(ruleId: String, enabled: Boolean) {
        scope.launch { repository.toggleParserRule(ruleId, enabled) }
    }

    fun deleteParserRule(ruleId: String) {
        scope.launch { repository.deleteParserRule(ruleId) }
    }
}
