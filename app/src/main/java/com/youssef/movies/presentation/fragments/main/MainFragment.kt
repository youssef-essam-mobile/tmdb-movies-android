package com.youssef.movies.presentation.fragments.main

import android.os.Bundle
import android.widget.Toast
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.TextView.OnEditorActionListener
import androidx.core.os.bundleOf
import androidx.databinding.DataBindingUtil
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import androidx.navigation.fragment.findNavController
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayout.OnTabSelectedListener
import com.google.android.material.tabs.TabLayoutMediator
import com.youssef.movies.R
import com.youssef.movies.adapters.GenreViewPagerAdapter
import com.youssef.movies.databinding.FragmentMainBinding
import com.youssef.movies.presentation.fragments.CategoryFragment
import com.youssef.movies.utils.Status
import com.youssef.movies.utils.hideKeyboard
import dagger.hilt.android.AndroidEntryPoint


@AndroidEntryPoint
class MainFragment : Fragment() {


    private lateinit var binding: FragmentMainBinding
    private val viewModel: MainViewModel by viewModels()
    private lateinit var gAdapter : GenreViewPagerAdapter



    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        binding = DataBindingUtil.inflate(inflater, R.layout.fragment_main, container, false)


        initialization()
        observeInsertionState()

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)


    }


    private fun observeInsertionState()
    {
        /*
        Collect the genre state inside a lifecycle-aware coroutine: collection starts when the
        fragment is STARTED and stops when it is STOPPED, so nothing keeps running in the background.
         */
        viewLifecycleOwner.lifecycleScope.launch {
            // repeatOnLifecycle launches the block in a new coroutine every time the
            // lifecycle is in the STARTED state (or above) and cancels it when it's STOPPED.
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Trigger the flow and start listening for values.
                // This happens when lifecycle is STARTED and stops
                // collecting when the lifecycle is STOPPED
                viewModel.getGenres.collect{

                        genres ->
                    when(genres.status)
                    {
                        Status.SUCCESS ->{
                            binding.progressBar.visibility=View.GONE

                            val tabsNames = arrayListOf<String>()
                            val genreList = genres.data?.genres.orEmpty()
                            if (genreList.isNotEmpty()) {
                                genreList.forEach { genre ->
                                    val fragmentObject = CategoryFragment()
                                    fragmentObject.arguments = Bundle().apply {
                                        putSerializable("genre", genre)
                                    }
                                    gAdapter.addFragment(fragmentObject)
                                    tabsNames.add(genre.name.orEmpty())
                                }
                                setupViewPager(tabsNames)
                            }


                        }
                        Status.ERROR ->{
                            binding.progressBar.visibility=View.GONE
                            showError(genres.message)
                        }
                        Status.LOADING -> {
                            binding.progressBar.visibility=View.VISIBLE


                        }
                    }

                }
            }
        }



    }

    private fun showError(message: String?) {
        message?.let {
            Toast.makeText(requireContext(), it, Toast.LENGTH_LONG).show()
        }
    }

    private fun searchAction()
    {
        val query : String=binding.searchFieldMain.text.toString()
        val bundle = bundleOf( Pair("query", query))

        binding.searchFieldMain.hideKeyboard()

        findNavController().navigate(R.id.action_main_to_searchFragment,bundle)
    }
    private fun initialization()
    {
        //get genres
        viewModel.getGenre()
        gAdapter = GenreViewPagerAdapter(fragmentManager = childFragmentManager, lifecycle)

        binding.assistantBtn.setOnClickListener {
            findNavController().navigate(R.id.action_main_to_assistantFragment)
        }


        //handle Search Actions
        binding.searchBtn.setOnClickListener {

            searchAction()
        }

        binding.searchFieldMain.setOnEditorActionListener(OnEditorActionListener { v, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
               searchAction()
                return@OnEditorActionListener true
            }
            false
        })

    }

    private fun setupViewPager(names :ArrayList<String>) {

        binding.tabDots.addOnTabSelectedListener(object : OnTabSelectedListener {
            override fun onTabSelected(tab1: TabLayout.Tab) {
                tab1.select()
            }

            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })


        binding.tabDots.tabMode = TabLayout.MODE_SCROLLABLE
        binding.pager.orientation = ViewPager2.ORIENTATION_HORIZONTAL
        binding.tabDots.layoutDirection = View.LAYOUT_DIRECTION_LTR
        binding.pager.adapter = gAdapter

        TabLayoutMediator(binding.tabDots, binding.pager) { tab, position ->
            tab.text = names[position]
        }.attach()
    }


}