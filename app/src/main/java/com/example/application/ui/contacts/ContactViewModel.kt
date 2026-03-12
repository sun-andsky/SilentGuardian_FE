package com.example.application.ui.contacts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.viewModelScope
import com.example.application.data.AppDatabase
import com.example.application.data.Contact
import com.example.application.data.ContactRepository
import kotlinx.coroutines.launch

class ContactViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: ContactRepository
    val allContacts: LiveData<List<Contact>>

    init {
        val dao = AppDatabase.getDatabase(application).contactDao()
        repository = ContactRepository(dao)
        allContacts = repository.allContacts
    }

    fun addContact(name: String, phone: String) = viewModelScope.launch {
        val count = repository.getCount()
        if (count < 5) {
            repository.insert(Contact(name = name, phone = phone))
        }
    }

    fun updateContact(contact: Contact) = viewModelScope.launch {
        repository.update(contact)
    }

    fun deleteContact(contact: Contact) = viewModelScope.launch {
        repository.delete(contact)
    }

    suspend fun getCount(): Int {
        return repository.getCount()
    }
}