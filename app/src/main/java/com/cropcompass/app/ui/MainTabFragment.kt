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
