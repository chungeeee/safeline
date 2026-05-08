package com.example.safeline.ui.Fragment

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.safeline.R
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.safeline.ui.Fragment.RecyclerViewAdapter.ImageitemRecyclerViewAdapter

/**
 * A fragment representing a list of Items.
 */
class ImageFragment : Fragment() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var imageAdapter: ImageitemRecyclerViewAdapter
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.image_list, container, false)
        recyclerView = view.findViewById(R.id.recyclerView)
        recyclerView.layoutManager = LinearLayoutManager(requireContext())

        val imageUris = arguments?.getStringArrayList(ARG_IMAGE_URI)
        imageAdapter = ImageitemRecyclerViewAdapter(requireContext(), ArrayList(imageUris))
        recyclerView.adapter = imageAdapter

        return view
    }



    companion object {
        private const val ARG_IMAGE_URI = "imageUri"

        @JvmStatic
        fun newInstance(imageUri: List<String>): ImageFragment {
            val fragment = ImageFragment()
            val args = Bundle()
            args.putStringArrayList(ARG_IMAGE_URI, ArrayList(imageUri))
            fragment.arguments = args
            return fragment
        }
    }

}