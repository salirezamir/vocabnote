package com.example.data.remote

import android.util.Log
import com.example.data.model.Notebook
import com.example.data.model.VocabEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "SupabaseSync"

class SupabaseSyncService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    suspend fun testConnection(projectUrl: String, anonKey: String): Result<String> =
        withContext(Dispatchers.IO) {
            val baseUrl = projectUrl.trim().trimEnd('/')
            val key = anonKey.trim()
            if (baseUrl.isBlank() || key.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Enter both Supabase URL and Anon Key."))
            }
            try {
                val request = Request.Builder()
                    .url("$baseUrl/rest/v1/notebooks?select=id&limit=1")
                    .addHeader("apikey", key)
                    .addHeader("Authorization", "Bearer $key")
                    .get()
                    .build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        Result.success("Supabase connection verified.")
                    } else {
                        Result.failure(Exception("Supabase returned HTTP ${response.code}. Ensure the SQL schema is created."))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Supabase test failed", e)
                Result.failure(Exception(e.localizedMessage ?: "Failed to reach Supabase"))
            }
        }

    suspend fun syncToSupabase(
        projectUrl: String,
        anonKey: String,
        notebooks: List<Notebook>,
        entries: List<VocabEntry>
    ): Result<String> = withContext(Dispatchers.IO) {
        val baseUrl = projectUrl.trim().trimEnd('/')
        val key = anonKey.trim()
        if (baseUrl.isBlank() || key.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Supabase URL and Anon Key are required."))
        }
        try {
            val nbArray = JSONArray().apply {
                notebooks.forEach { nb ->
                    put(
                        JSONObject().apply {
                            put("id", nb.id)
                            put("name", nb.name)
                        }
                    )
                }
            }
            if (nbArray.length() > 0) {
                val nbReq = Request.Builder()
                    .url("$baseUrl/rest/v1/notebooks")
                    .addHeader("apikey", key)
                    .addHeader("Authorization", "Bearer $key")
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "resolution=merge-duplicates")
                    .post(nbArray.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(nbReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(Exception("Supabase notebook sync failed (HTTP ${resp.code})"))
                    }
                }
            }

            val entryArray = JSONArray().apply {
                entries.forEach { entry ->
                    put(
                        JSONObject().apply {
                            put("id", entry.id)
                            put("notebook_id", entry.notebookId)
                            put("word", entry.word)
                            put("pronunciation", entry.pronunciation)
                            put("audio_url", entry.audioUrl)
                            put("word_family", JSONArray(entry.wordFamily))
                            put("meaning", entry.meaning)
                            put("synonyms", JSONArray(entry.synonyms))
                            put("antonyms", JSONArray(entry.antonyms))
                            put("collocations", JSONArray(entry.collocations))
                            put("example", entry.example)
                            put("mastery_status", entry.masteryStatus)
                        }
                    )
                }
            }
            if (entryArray.length() > 0) {
                val entryReq = Request.Builder()
                    .url("$baseUrl/rest/v1/entries")
                    .addHeader("apikey", key)
                    .addHeader("Authorization", "Bearer $key")
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "resolution=merge-duplicates")
                    .post(entryArray.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(entryReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(Exception("Supabase entries sync failed (HTTP ${resp.code})"))
                    }
                }
            }

            Result.success("Synced ${notebooks.size} notebook(s) and ${entries.size} word(s) to Supabase.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Supabase sync failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Supabase sync error"))
        }
    }

    companion object {
        val SQL_SETUP_SCRIPT: String = """
CREATE TABLE IF NOT EXISTS public.notebooks (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  created_at TIMESTAMPTZ DEFAULT now(),
  updated_at TIMESTAMPTZ DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.entries (
  id TEXT PRIMARY KEY,
  notebook_id TEXT NOT NULL REFERENCES public.notebooks(id) ON DELETE CASCADE,
  word TEXT NOT NULL,
  pronunciation TEXT DEFAULT '',
  audio_url TEXT DEFAULT '',
  word_family JSONB DEFAULT '[]'::jsonb,
  meaning TEXT DEFAULT '',
  synonyms JSONB DEFAULT '[]'::jsonb,
  antonyms JSONB DEFAULT '[]'::jsonb,
  collocations JSONB DEFAULT '[]'::jsonb,
  example TEXT DEFAULT '',
  mastery_status TEXT DEFAULT 'NEW',
  created_at TIMESTAMPTZ DEFAULT now(),
  updated_at TIMESTAMPTZ DEFAULT now()
);
        """.trimIndent()
    }
}
