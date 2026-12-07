package com.ariel.registrocompras

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
 private val prefs by lazy { getSharedPreferences("compras", MODE_PRIVATE) }
 private val entries = mutableListOf<Pair<String, Long>>()
 private val paid = mutableListOf<String>()
 private lateinit var totalView: TextView
 private lateinit var listView: LinearLayout
 private lateinit var historyView: TextView
 private lateinit var amount: EditText
 private lateinit var note: EditText
 private lateinit var status: TextView
 private var photoUri: Uri? = null
 private val fmt = NumberFormat.getCurrencyInstance(Locale("es", "AR"))
 private fun money(cents: Long) = fmt.format(cents / 100.0)
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); load(); build(); refresh() }
 private fun text(s: String, size: Float = 16f): TextView = TextView(this).apply { text=s; textSize=size; setTextColor(Color.rgb(25,43,61)); setPadding(4,10,4,10) }
 private fun button(s: String, action: () -> Unit): Button = Button(this).apply { text=s; setOnClickListener { action() } }
 private fun build() {
  val scroll=ScrollView(this); val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(22,22,22,30); setBackgroundColor(Color.rgb(241,246,250)) }; scroll.addView(root); setContentView(scroll)
  root.addView(text("REGISTRO DE COMPRAS",25f).apply { setTextColor(Color.rgb(0,99,112)); gravity=Gravity.CENTER; setTypeface(null,1) })
  root.addView(text("TOTAL DE LA CUENTA ACTUAL")); totalView=text("",36f).apply { setTextColor(Color.rgb(0,116,105)); setTypeface(null,1) };root.addView(totalView)
  root.addView(button("PAGAR Y CERRAR CUENTA") { pay() })
  root.addView(text("Agregar una compra",21f))
  root.addView(button("SACAR FOTO DEL COMPROBANTE") { takePhoto() })
  root.addView(button("ELEGIR FOTO DE GALERIA") { pickPhoto() })
  status=text("Podés cargar el importe manualmente. Revisá siempre el valor detectado.",13f);root.addView(status)
  root.addView(text("Importe de la compra:"));amount=EditText(this).apply { hint="Ej.: 12500,50";inputType=InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED };root.addView(amount)
  root.addView(text("Descripción (opcional):"));note=EditText(this).apply { hint="Ej.: Almacén";inputType=InputType.TYPE_CLASS_TEXT };root.addView(note)
  root.addView(button("AGREGAR A LA CUENTA") { add() })
  root.addView(text("Compras de esta cuenta",21f));listView=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL };root.addView(listView)
  root.addView(text("CUENTAS PAGADAS",21f));historyView=text("");root.addView(historyView)
 }
 private fun parseCents(raw: String): Long? { var s=raw.trim().replace("$", "").replace(" ", "");if(s.isBlank()||s.startsWith("-"))return null
  val comma=s.lastIndexOf(',');val dot=s.lastIndexOf('.');s=when { comma>=0&&dot>=0 -> if(comma>dot)s.replace(".","").replace(',','.') else s.replace(",","");comma>=0 -> if(s.length-comma-1<=2)s.replace(',','.') else s.replace(",","");dot>=0&&s.length-dot-1==3 -> s.replace(".","");else->s }
  val n=s.toBigDecimalOrNull()?:return null; if(n<=java.math.BigDecimal.ZERO||n>java.math.BigDecimal("1000000000000"))return null
  return try { n.multiply(java.math.BigDecimal(100)).setScale(0,java.math.RoundingMode.HALF_UP).longValueExact() } catch(e:Exception){null}
 }
 private fun add(){ val cents=parseCents(amount.text.toString());if(cents==null){toast("Ingresá un importe válido");return};entries.add(Pair(note.text.toString().ifBlank { "Compra ${entries.size+1}" },cents));amount.setText("");note.setText("");save();refresh();status.text="Compra agregada correctamente" }
 private fun pay(){if(entries.isEmpty()){toast("No hay compras para pagar");return};val total=entries.sumOf { it.second };AlertDialog.Builder(this).setTitle("Confirmar pago").setMessage("¿Cerrar cuenta por ${money(total)}? Se guardará en historial y comenzará una nueva.").setNegativeButton("Cancelar",null).setPositiveButton("PAGAR"){_,_->paid.add("${SimpleDateFormat("dd/MM/yyyy HH:mm",Locale("es","AR")).format(Date())} · ${entries.size} compras · ${money(total)}");entries.clear();save();refresh();status.text="Cuenta pagada. Podés comenzar otra."}.show() }
 private fun refresh(){totalView.text=money(entries.sumOf { it.second });listView.removeAllViews();if(entries.isEmpty())listView.addView(text("Sin compras todavía"));entries.forEachIndexed { i,e -> val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL };row.addView(text("${e.first}: ${money(e.second)}"),LinearLayout.LayoutParams(0,-2,1f));row.addView(button("QUITAR") { entries.removeAt(i);save();refresh() });listView.addView(row) };historyView.text=if(paid.isEmpty())"Sin cuentas pagadas" else paid.asReversed().joinToString("\n\n") }
 private fun save(){val a=JSONArray();entries.forEach { a.put(JSONObject().put("note",it.first).put("cents",it.second)) };val h=JSONArray();paid.forEach { h.put(it) };prefs.edit().putString("current",a.toString()).putString("history",h.toString()).apply() }
 private fun load(){try { val a=JSONArray(prefs.getString("current","[]"));for(i in 0 until a.length()){val o=a.getJSONObject(i);entries.add(Pair(o.getString("note"),o.getLong("cents"))) };val h=JSONArray(prefs.getString("history","[]"));for(i in 0 until h.length())paid.add(h.getString(i)) }catch(_:Exception){} }
 private fun takePhoto(){try { val file=File.createTempFile("comprobante_",".jpg",cacheDir);photoUri=FileProvider.getUriForFile(this,"$packageName.files",file);val intent=Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,photoUri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION);startActivityForResult(intent,1) }catch(e:Exception){toast("No se pudo abrir la cámara: ${e.message}")} }
 private fun pickPhoto(){try { startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).apply { type="image/*";addCategory(Intent.CATEGORY_OPENABLE) },2) }catch(e:Exception){toast("No se pudo abrir galería")}}
 @Deprecated("Deprecated in Java") override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data);if(resultCode!=RESULT_OK)return;val uri=if(requestCode==1)photoUri else if(requestCode==2)data?.data else null;if(uri==null)return;status.text="Leyendo comprobante...";try { val image=InputImage.fromFilePath(this,uri);TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(image).addOnSuccessListener { result -> val lines=result.textBlocks.flatMap { it.lines }.map { it.text };val candidate=lines.mapNotNull { line -> val label=Regex("total|importe|pagar|cuenta",RegexOption.IGNORE_CASE).containsMatchIn(line);val numbers=Regex("\\d[\\d.,]*").findAll(line).mapNotNull { parseCents(it.value) }.toList();numbers.maxOrNull()?.let { Triple(it,label,line) } }.sortedWith(compareByDescending<Triple<Long,Boolean,String>> { it.second }.thenByDescending { it.first }).firstOrNull();if(candidate==null){status.text="No se encontró un importe. Ingresalo manualmente."}else{amount.setText(String.format(Locale.US,"%.2f",candidate.first/100.0).replace('.',','));status.text="Importe sugerido: ${money(candidate.first)}. VERIFICÁ que sea el total antes de agregar."} }.addOnFailureListener { status.text="No se pudo leer la imagen. Ingresá el importe manualmente." } }catch(e:Exception){status.text="Imagen no legible. Ingresá el importe manualmente."} }
 private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()
}
