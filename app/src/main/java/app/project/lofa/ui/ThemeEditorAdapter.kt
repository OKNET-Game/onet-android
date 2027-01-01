package app.project.lofa.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Outline
import android.util.LruCache
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import androidx.recyclerview.widget.RecyclerView
import app.project.lofa.databinding.ItemEditorAddSlotBinding
import app.project.lofa.databinding.ItemEditorImageSlotBinding
import app.project.lofa.theme.CustomThemeImage
import app.project.lofa.theme.CustomThemeRules
import java.io.File
import java.util.Collections

class ThemeEditorAdapter(
    private val fileProvider: (String) -> File,
    private val onImageTap: (position: Int, anchor: View) -> Unit,
    private val onAddTap: () -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var items: MutableList<CustomThemeImage> = mutableListOf()

    // Cache thumbnail kecil di memori (128x128px ~64KB per tile) agar drag-and-drop mulus tanpa lag disk.
    private val thumbCache = object : LruCache<String, Bitmap>(32) {}

    fun submitList(images: List<CustomThemeImage>) {
        items = images.toMutableList()
        notifyDataSetChanged()
    }

    /** Sinkronkan urutan internal adapter selama user drag antar slot. */
    fun moveItem(from: Int, to: Int) {
        if (from !in items.indices || to !in items.indices || from == to) return
        if (from < to) {
            for (i in from until to) Collections.swap(items, i, i + 1)
        } else {
            for (i in from downTo to + 1) Collections.swap(items, i, i - 1)
        }
        notifyItemMoved(from, to)
    }

    fun isAddSlot(position: Int): Boolean =
        items.size < CustomThemeRules.MAX_IMAGES && position == items.size

    fun imageCount(): Int = items.size

    override fun getItemViewType(position: Int): Int =
        if (isAddSlot(position)) VIEW_TYPE_ADD else VIEW_TYPE_IMAGE

    override fun getItemCount(): Int =
        if (items.size < CustomThemeRules.MAX_IMAGES) items.size + 1 else items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == VIEW_TYPE_ADD) {
            AddVH(ItemEditorAddSlotBinding.inflate(inflater, parent, false))
        } else {
            val binding = ItemEditorImageSlotBinding.inflate(inflater, parent, false)
            // Clip gambar mengikuti sudut lengkung dalam bg_tile_frame (sesuaikan 7f jika radius frame berbeda).
            val innerRadius = 11f * parent.resources.displayMetrics.density // sesuaikan ke 10f / 12f / 14f
            binding.ivTilePhoto.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val left = view.paddingLeft
                    val top = view.paddingTop
                    val right = (view.width - view.paddingRight).coerceAtLeast(left)
                    val bottom = (view.height - view.paddingBottom).coerceAtLeast(top)
                    outline.setRoundRect(left, top, right, bottom, innerRadius)
                }
            }
            binding.ivTilePhoto.clipToOutline = true
            ImageVH(binding)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is AddVH -> holder.binding.btnAddSlot.setOnClickListener { onAddTap() }
            is ImageVH -> {
                val img = items[position]
                holder.binding.tvSlotNumber.text = (position + 1).toString()
                holder.binding.ivTilePhoto.setImageBitmap(loadThumb(img.fileName))
                holder.binding.tileContainer.setOnClickListener {
                    val pos = holder.adapterPosition
                    if (pos in items.indices) onImageTap(pos, holder.binding.tileContainer)
                }
            }
        }
    }

    private fun loadThumb(fileName: String): Bitmap? {
        thumbCache.get(fileName)?.let { return it }
        val file = fileProvider(fileName)
        if (!file.exists()) return null
        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
        return BitmapFactory.decodeFile(file.absolutePath, opts)?.also {
            thumbCache.put(fileName, it)
        }
    }

    class ImageVH(val binding: ItemEditorImageSlotBinding) : RecyclerView.ViewHolder(binding.root)
    class AddVH(val binding: ItemEditorAddSlotBinding) : RecyclerView.ViewHolder(binding.root)

    companion object {
        const val VIEW_TYPE_IMAGE = 1
        const val VIEW_TYPE_ADD = 2
    }
}
