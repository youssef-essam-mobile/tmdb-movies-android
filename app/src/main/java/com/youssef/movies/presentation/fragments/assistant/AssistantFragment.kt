package com.youssef.movies.presentation.fragments.assistant

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.youssef.movies.R
import com.youssef.movies.adapters.RecommendationAdapter
import com.youssef.movies.databinding.FragmentAssistantBinding
import com.youssef.movies.domain.models.AssistantAnswer
import com.youssef.movies.domain.models.Movie
import com.youssef.movies.domain.models.Recommendation
import com.youssef.movies.utils.Resource
import com.youssef.movies.utils.Status
import com.youssef.movies.utils.hideKeyboard
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * The assistant screen: one field for the request, then the answer as cards.
 *
 * It only draws the state the ViewModel exposes; the network, the tools and the parsing stay below
 * the fragment, so a missing key or a failed request is a message on this screen, not a crash.
 */
@AndroidEntryPoint
class AssistantFragment : Fragment() {

    private lateinit var binding: FragmentAssistantBinding
    private val viewModel: AssistantViewModel by viewModels()
    private lateinit var adapter: RecommendationAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentAssistantBinding.inflate(inflater, container, false)

        adapter = RecommendationAdapter { recommendation -> openDetails(recommendation) }
        binding.recommendations.layoutManager = LinearLayoutManager(requireContext())
        binding.recommendations.adapter = adapter

        binding.askButton.setOnClickListener { ask() }
        binding.question.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                ask()
                true
            } else {
                false
            }
        }

        observeState()
        return binding.root
    }

    private fun ask() {
        binding.question.hideKeyboard()
        viewModel.ask(binding.question.text?.toString().orEmpty())
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state -> render(state) }
            }
        }
    }

    private fun render(state: Resource<AssistantAnswer>) {
        val answer = state.data
        val streaming = answer?.streaming == true
        // The spinner covers the wait before the first word; once text is arriving the summary
        // itself is the progress, and the button stays off until the cards land.
        val waiting = state.status == Status.LOADING || (streaming && answer?.summary.isNullOrBlank())
        val message = state.message?.takeIf { state.status == Status.ERROR }

        binding.progress.visibility = if (waiting) View.VISIBLE else View.GONE
        binding.askButton.isEnabled = !waiting && !streaming

        binding.message.text = message.orEmpty()
        binding.message.visibility = if (message.isNullOrBlank()) View.GONE else View.VISIBLE

        val summary = answer?.summary.orEmpty()
        binding.summary.text = summary
        binding.summary.visibility = if (summary.isBlank()) View.GONE else View.VISIBLE

        val toolCount = answer?.toolsUsed?.size ?: 0
        binding.toolsUsed.text = if (toolCount > 0) {
            resources.getQuantityString(R.plurals.assistant_tools_used, toolCount, toolCount)
        } else {
            ""
        }
        binding.toolsUsed.visibility = if (toolCount > 0) View.VISIBLE else View.GONE

        adapter.submitList(if (state.status == Status.SUCCESS) answer?.recommendations.orEmpty() else emptyList())
    }

    /** The card already carries the TMDB fields, so the details screen opens without another request. */
    private fun openDetails(recommendation: Recommendation) {
        val movieId = recommendation.tmdbId ?: return
        val movie = Movie(
            id = movieId,
            title = recommendation.title,
            overview = recommendation.overview,
            poster_path = recommendation.posterPath,
            release_date = recommendation.year?.toString(),
            vote_average = recommendation.voteAverage,
        )
        val bundle = Bundle().apply { putSerializable("movie", movie) }
        findNavController().navigate(R.id.action_assistant_to_Movie_details, bundle)
    }
}
