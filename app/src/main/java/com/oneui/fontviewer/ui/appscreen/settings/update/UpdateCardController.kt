package com.oneui.fontviewer.ui.appscreen.settings.update

import android.view.View

import androidx.lifecycle.ViewModelProvider
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat

import com.oneui.fontviewer.R
import com.oneui.fontviewer.ui.core.update.UpdateLauncher
import com.oneui.fontviewer.ui.core.viewmodel.UpdateViewModel
import com.oneui.fontviewer.ui.core.widget.preference.UpdateCardPreference

/**
 * يتحكم ببطاقة "يتوفر تحديث جديد" في أعلى الإعدادات.
 *
 * البطاقة معرّفة في preferences.xml وتُحذف هنا إذا لم يكن هناك تحديث
 * أو إذا ضغط المستخدم "ليس الآن" في جلسة الإعدادات الحالية.
 *
 * مهم: [attach] يجب أن تُستدعى من onCreatePreferences (قبل ربط القائمة بالمحوّل)،
 * وليس من onStart أو onResume. إضافة عنصر أو حذفه بعد الربط يجعل المحوّل يحدّث القائمة في
 * رسالة مؤجلة بعد أول رسم، فيتغير طول القائمة بعد أن استعاد RecyclerView موضع التمرير، ويضيع
 * الموضع عند تغيير اللغة أو الثيم إذا كانت القائمة قصيرة (نفس مشكلة بطاقة الروابط السفلية).
 * لذلك لا نُظهر البطاقة أبداً بعد بناء الشاشة، ونكتفي بحذفها (بسبب ضغط المستخدم أو اختفاء التحديث).
 */
class UpdateCardController(private val mFragment: PreferenceFragmentCompat) {

    private val mViewModel: UpdateViewModel =
        ViewModelProvider(mFragment.requireActivity()).get(UpdateViewModel::class.java)

    /** تُستدعى من onCreatePreferences بعد setPreferencesFromResource. */
    fun attach() {
        val shouldShow = mViewModel.isUpdateAvailable && !mViewModel.isUpdateCardDismissed
        if (!shouldShow) {
            removeCard()
            return
        }

        val card = mFragment.findPreference<UpdateCardPreference>(KEY_UPDATE_CARD) ?: return

        val context = mFragment.requireContext()
        card.setButtons(
            context.getString(R.string.update_card_not_now),
            View.OnClickListener { onNotNowClicked() },
            context.getString(R.string.update_card_update),
            View.OnClickListener { onUpdateClicked() }
        )

        // إذا اختفى التحديث أثناء فتح الإعدادات (مثلاً أكد التحقق في "حول التطبيق" أنه غير متوفر)
        // نحذف البطاقة فقط. لا نضيفها أبداً بعد بناء الشاشة، انظر تعليق الكلاس.
        mViewModel.availableUpdate.observe(mFragment) { update ->
            if (update == null) {
                removeCard()
            }
        }
    }

    private fun onNotNowClicked() {
        mViewModel.dismissUpdateCard()
        removeCard()
    }

    private fun onUpdateClicked() {
        UpdateLauncher.open(
            mFragment.requireContext(), mViewModel.installSource,
            mViewModel.availableUpdateNow
        )
    }

    private fun removeCard() {
        val screen = mFragment.preferenceScreen ?: return
        val card = screen.findPreference<Preference>(KEY_UPDATE_CARD)
        if (card != null) {
            screen.removePreference(card)
        }
    }

    companion object {
        private const val KEY_UPDATE_CARD = "update_card"
    }
}
