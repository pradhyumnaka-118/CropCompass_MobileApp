package com.cropcompass.app.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout

/** Hosts one straightforward tab while the activity owns persistent navigation and data workflows. */
class MainTabFragment:Fragment(){
    override fun onCreateView(inflater:LayoutInflater,container:ViewGroup?,savedInstanceState:Bundle?):View {
        val scroll=ScrollView(requireContext())
        val body=LinearLayout(requireContext()).apply{orientation=LinearLayout.VERTICAL;val density=resources.displayMetrics.density;setPadding((20*density).toInt(),(18*density).toInt(),(20*density).toInt(),(28*density).toInt())}
        scroll.addView(body)
        return if (requireArguments().getString(ARG_TAB) == "prices") {
            SwipeRefreshLayout(requireContext()).apply { addView(scroll) }
        } else scroll
    }
    override fun onViewCreated(view:View,savedInstanceState:Bundle?){super.onViewCreated(view,savedInstanceState);val swipe=view as? SwipeRefreshLayout;val scroll=if(swipe!=null) swipe.getChildAt(swipe.childCount - 1) as ScrollView else view as ScrollView;val body=scroll.getChildAt(0) as LinearLayout;(requireActivity() as MainActivity).renderTab(requireArguments().getString(ARG_TAB,"home"),body,swipe,viewLifecycleOwner.lifecycleScope)}
    companion object{
        private const val ARG_TAB="tab"
        fun newInstance(tab:String)=MainTabFragment().apply{arguments=Bundle().apply{putString(ARG_TAB,tab)}}
    }
}

internal fun LinearLayout.pageHeader(title: String) = pageHeader(android.widget.TextView(context).apply {
    text = title
    textSize = 24f
    setTypeface(typeface, android.graphics.Typeface.BOLD)
    setTextColor(context.getColor(com.cropcompass.app.R.color.ink))
})

internal fun LinearLayout.pageHeader(content: View, action: View? = null) {
    val density = resources.displayMetrics.density
    fun dp(value: Int) = (value * density).toInt()
    val panel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(context.getColor(com.cropcompass.app.R.color.pale_green))
            setStroke(dp(1), context.getColor(com.cropcompass.app.R.color.green) and 0xffffff or 0x40000000)
        }
        val brand = android.widget.TextView(context).apply {
            text = "CROP COMPASS"
            letterSpacing = 0.14f
            textSize = 11f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(context.getColor(com.cropcompass.app.R.color.green_dark))
            setPadding(0, 0, 0, dp(4))
        }
        if (action == null) addView(brand) else {
            addView(LinearLayout(context).apply {
                gravity = android.view.Gravity.CENTER_VERTICAL
                addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
                addView(action, LinearLayout.LayoutParams(dp(48), dp(48)))
            }, LinearLayout.LayoutParams(-1, -2))
        }
        addView(content, LinearLayout.LayoutParams(-1, -2))
    }
    addView(panel, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
}
