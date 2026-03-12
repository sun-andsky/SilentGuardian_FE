package com.example.application.ui.contacts

import android.os.Bundle
import android.view.LayoutInflater
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.application.R
import com.example.application.data.Contact
import com.google.android.material.bottomsheet.BottomSheetDialog
import android.widget.ImageView

class ContactsActivity : AppCompatActivity() {

    private val viewModel: ContactViewModel by viewModels()
    private lateinit var adapter: ContactAdapter
    private lateinit var tvContactCount: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_contacts)

        tvContactCount = findViewById(R.id.tvContactCount)

        // Setup RecyclerView
        adapter = ContactAdapter(
            onEdit = { contact -> showBottomSheet(contact) },
            onDelete = { contact -> showDeleteConfirmation(contact) }
        )

        findViewById<RecyclerView>(R.id.rvContacts).apply {
            layoutManager = LinearLayoutManager(this@ContactsActivity)
            adapter = this@ContactsActivity.adapter
        }

        // Observe contacts
        viewModel.allContacts.observe(this) { contacts ->
            adapter.submitList(contacts)
            tvContactCount.text = "${contacts.size} / 5"
        }

        // Add contact button
        findViewById<androidx.cardview.widget.CardView>(R.id.cardAddContact)
            .setOnClickListener {
                viewModel.allContacts.value?.let { contacts ->
                    if (contacts.size >= 5) {
                        Toast.makeText(
                            this,
                            "Maximum 5 contacts allowed",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        showBottomSheet(null)
                    }
                } ?: showBottomSheet(null)
            }

        // Back button
        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { finish() }
        })
    }

    private fun showBottomSheet(existingContact: Contact?) {
        val dialog = BottomSheetDialog(this, R.style.BottomSheetTheme)
        val view = LayoutInflater.from(this)
            .inflate(R.layout.bottom_sheet_add_contact, null)

        val tvTitle = view.findViewById<TextView>(R.id.tvBottomSheetTitle)
        val etName = view.findViewById<EditText>(R.id.etName)
        val etPhone = view.findViewById<EditText>(R.id.etPhone)
        val btnSave = view.findViewById<com.google.android.material.button.MaterialButton>(
            R.id.btnSaveContact
        )

        // If editing fill existing data
        if (existingContact != null) {
            tvTitle.text = "Edit Contact"
            etName.setText(existingContact.name)
            etPhone.setText(existingContact.phone)
            btnSave.text = "Update Contact"
        }

        btnSave.setOnClickListener {
            val name = etName.text.toString().trim()
            val phone = etPhone.text.toString().trim()

            if (name.isEmpty()) {
                etName.error = "Name is required"
                return@setOnClickListener
            }
            if (phone.isEmpty()) {
                etPhone.error = "Phone number is required"
                return@setOnClickListener
            }
            if (phone.length < 10) {
                etPhone.error = "Enter a valid phone number"
                return@setOnClickListener
            }

            if (existingContact != null) {
                viewModel.updateContact(
                    existingContact.copy(name = name, phone = phone)
                )
                Toast.makeText(this, "Contact updated", Toast.LENGTH_SHORT).show()
            } else {
                viewModel.addContact(name, phone)
                Toast.makeText(this, "Contact added", Toast.LENGTH_SHORT).show()
            }

            dialog.dismiss()
        }

        dialog.setContentView(view)
        dialog.show()
    }

    private fun showDeleteConfirmation(contact: Contact) {
        val dialog = BottomSheetDialog(this, R.style.BottomSheetTheme)
        val view = LayoutInflater.from(this)
            .inflate(R.layout.bottom_sheet_delete_confirm, null)

        view.findViewById<TextView>(R.id.tvDeleteName).text =
            "Delete ${contact.name}?"

        view.findViewById<com.google.android.material.button.MaterialButton>(
            R.id.btnConfirmDelete
        ).setOnClickListener {
            viewModel.deleteContact(contact)
            Toast.makeText(this, "${contact.name} removed", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }

        view.findViewById<com.google.android.material.button.MaterialButton>(
            R.id.btnCancelDelete
        ).setOnClickListener {
            dialog.dismiss()
        }

        dialog.setContentView(view)
        dialog.show()
    }
}