package com.example.safeline.ui.Fragment.RecyclerViewAdapter

import android.content.Context
import android.net.Uri
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.example.safeline.R

class ImageitemRecyclerViewAdapter(
    private val context: Context,
    private val imageUris: ArrayList<String>,
) : RecyclerView.Adapter<ImageitemRecyclerViewAdapter.ImageViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ImageViewHolder {
        val view = LayoutInflater.from(context).inflate(R.layout.image_item, parent, false)
        return ImageViewHolder(view)
    }

    override fun onBindViewHolder(holder: ImageViewHolder, position: Int) {
        val uri = Uri.parse(imageUris[position])
        holder.imageView.setImageURI(uri)
    }

    override fun getItemCount(): Int = imageUris.size


    inner class ImageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val imageView = itemView.findViewById<ImageView>(R.id.imageView)
    }

}