package com.supernova.launcher.k4cher.campo.reading

import android.os.Bundle
import androidx.activity.ComponentActivity
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ActivityK4cherPoemBinding
import com.supernova.launcher.k4cher.campo.FieldDrawable

// k4cher CAMPO lecturas: the poem of the day, whole, on its own field. The
// minute spent here counts as reading too; a tap on the field closes it.
class PoemActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(R.color.campo_bg)
        val binding = ActivityK4cherPoemBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ReadingClock(this)
        FieldDrawable.paint(binding.poemField, R.color.campo_poem_field)
        val poem = Poems.ofDay(this)
        if (poem == null) {
            finish()
            return
        }
        binding.poemTitle.text = poem.title
        binding.poemText.text = poem.text
        binding.poemAuthor.text = listOfNotNull(poem.author, poem.year?.toString()).joinToString(" · ")
        binding.poemField.setOnClickListener { finish() }
        ReadingViews.insetScroll(binding.poemScroll)
    }
}
