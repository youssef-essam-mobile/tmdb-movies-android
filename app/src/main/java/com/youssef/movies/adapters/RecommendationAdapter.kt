package com.youssef.movies.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.youssef.movies.databinding.RowRecommendationBinding
import com.youssef.movies.domain.models.Recommendation

/** The cards under the assistant's answer: poster, title, year and rating, and the reason. */
class RecommendationAdapter(
    private val onOpen: (Recommendation) -> Unit,
) : ListAdapter<Recommendation, RecommendationAdapter.Card>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Card =
        Card(RowRecommendationBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Card, position: Int) = holder.bind(getItem(position))

    inner class Card(private val binding: RowRecommendationBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(recommendation: Recommendation) {
            binding.item = recommendation
            binding.root.setOnClickListener { onOpen(recommendation) }
            binding.executePendingBindings()
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<Recommendation>() {
        override fun areItemsTheSame(oldItem: Recommendation, newItem: Recommendation): Boolean =
            oldItem.tmdbId == newItem.tmdbId && oldItem.title == newItem.title

        override fun areContentsTheSame(oldItem: Recommendation, newItem: Recommendation): Boolean =
            oldItem == newItem
    }
}
