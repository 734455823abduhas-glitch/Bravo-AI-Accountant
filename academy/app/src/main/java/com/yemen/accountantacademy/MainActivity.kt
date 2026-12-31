package com.yemen.accountantacademy
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yemen.accountantacademy.content.*
import com.yemen.accountantacademy.data.*
import kotlinx.coroutines.launch

private val navy=Color(0xFF123047)
private val teal=Color(0xFF087E80)
private val page=Color(0xFFF4F7F8)
private val green=Color(0xFF167447)
private val red=Color(0xFFB42318)

class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContent{App(AcademyDatabase.get(this))}}
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun App(db:AcademyDatabase){
 var screen by remember{mutableStateOf("home")}
 var cat by remember{mutableStateOf("all")}
 val dao=db.attempts()
 val total by dao.total().collectAsStateWithLifecycle(0)
 val correct by dao.correct().collectAsStateWithLifecycle(0)
 val wrong by dao.wrong().collectAsStateWithLifecycle(0)
 val practiced by dao.practiced().collectAsStateWithLifecycle(0)
 val scope= rememberCoroutineScope()
 MaterialTheme(colorScheme=lightColorScheme(primary=teal,secondary=navy,background=page)){
  Scaffold(containerColor=page,topBar={if(screen!="home") TopAppBar(title={Text(if(screen=="quiz")"التدريب العملي" else if(screen=="guide")"دليل العمل المحاسبي" else "سجل التقدم",fontWeight=FontWeight.Bold)},navigationIcon={IconButton(onClick={screen="home"}){Icon(Icons.Default.ArrowBack,"رجوع")}},colors=TopAppBarDefaults.topAppBarColors(containerColor=Color.White))}){pad->
   when(screen){
    "home"->Home(pad,total,correct,practiced,{cat=it;screen="quiz"},{screen="guide"},{screen="progress"})
    "quiz"->Quiz(pad,cat,{q,i->scope.launch{dao.add(Attempt(questionId=q.id,category=q.cat,selected=i,correct=q.answer,isCorrect=i==q.answer))}},{screen="home"})
    "guide"->Guide(pad)
    else->Progress(pad,total,correct,wrong,practiced)
   }
  }
 }
}
@Composable private fun Home(p:PaddingValues,total:Int,correct:Int,practiced:Int,start:(String)->Unit,guide:()->Unit,progress:()->Unit){
 LazyColumn(Modifier.fillMaxSize().padding(p),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  item{Card(colors=CardDefaults.cardColors(containerColor=navy),shape=RoundedCornerShape(22.dp)){Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
   Text("أكاديمية المحاسب العملي",color=Color(0xFFB9E7E3),fontSize=13.sp)
   Text("تعلّم المحاسبة\nبمواقف من واقع العمل",color=Color.White,fontSize=25.sp,fontWeight=FontWeight.ExtraBold)
   Text("تدريب مهني وفق بيئة الشركات اليمنية",color=Color.White.copy(alpha=.85f))
   Text("بنك الأسئلة: "+Bank.qs.size+" موقفاً تدريبياً",color=Color.White,fontSize=12.sp)
  }}}
  item{Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){Metric("إجابات صحيحة",correct.toString(),Modifier.weight(1f));Metric("أسئلة مختلفة",practiced.toString(),Modifier.weight(1f))}}
  item{Text("اختر مجال التدريب",fontSize=19.sp,fontWeight=FontWeight.Bold,color=navy)}
  items(Bank.categories){(id,name)->Card(Modifier.fillMaxWidth().clickable{start(id)},shape=RoundedCornerShape(14.dp),border=BorderStroke(1.dp,Color(0xFFE1E8EA)),colors=CardDefaults.cardColors(containerColor=Color.White)){
   Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.MenuBook,null,tint=teal);Column(Modifier.weight(1f).padding(horizontal=12.dp)){Text(name,fontWeight=FontWeight.Bold,color=navy);Text(Bank.qs.count{it.cat==id}.toString()+" مواقف تدريبية",fontSize=12.sp,color=Color.Gray)};Icon(Icons.Default.ChevronLeft,null,tint=teal)}
  }}
  item{OutlinedButton(onClick=guide,modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Book,null);Spacer(Modifier.width(8.dp));Text("دليل خطوات العمل المحاسبي")};OutlinedButton(onClick=progress,modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Assessment,null);Spacer(Modifier.width(8.dp));Text("سجل التقدم والنتائج - "+total+" محاولة")}}
  item{Text("المحتوى تدريبي. راجع التشريعات والتعليمات اليمنية الرسمية السارية قبل تطبيق أي نسبة ضريبية أو إجراء قانوني.",fontSize=11.sp,color=Color.Gray)}
 }
}
@Composable private fun Metric(title:String,value:String,modifier:Modifier){
 Card(modifier,shape=RoundedCornerShape(14.dp),colors=CardDefaults.cardColors(containerColor=Color.White)){Column(Modifier.padding(13.dp)){Icon(Icons.Default.CheckCircle,null,tint=teal);Text(value,fontSize=23.sp,fontWeight=FontWeight.Bold,color=navy);Text(title,fontSize=11.sp,color=Color.Gray)}}
}

@Composable private fun DocumentPreview(q:Q){
 Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(8.dp),border=BorderStroke(1.dp,Color(0xFFD8CCAE)),colors=CardDefaults.cardColors(containerColor=Color(0xFFFFF8E8))){
  Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
    Text("ملف مستندات المنشأة",fontSize=11.sp,color=Color(0xFF76664A),fontWeight=FontWeight.Bold)
    Surface(color=Color(0xFF174F47),shape=RoundedCornerShape(4.dp)){Text(q.documentStatus,Modifier.padding(horizontal=9.dp,vertical=5.dp),fontSize=10.sp,color=Color.White)}
   }
   Divider(color=Color(0xFFD8CCAE))
   Text(q.documentType.uppercase(),fontSize=12.sp,color=Color(0xFF174F47),fontWeight=FontWeight.Bold)
   Text(q.title,fontSize=22.sp,color=Color(0xFF1C3933),fontWeight=FontWeight.ExtraBold)
   Text("مرجع المستند: "+(q.reference.ifBlank{"غير محدد"}),fontSize=12.sp,color=Color(0xFF675D4A))
   Divider(color=Color(0xFFE4D9C3))
   DocumentLine("التاريخ",q.documentDate.ifBlank{"حسب ملف الحالة"})
   DocumentLine("الجهة",q.counterparty.ifBlank{"راجع بيانات الحالة"})
   DocumentLine("القيمة / الكمية",q.amount.ifBlank{"راجع تفاصيل المستند"})
   DocumentLine("الحساب المقترح للفحص",q.proposedAccount)
   Divider(color=Color(0xFFE4D9C3))
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
    Text("مستوى المخاطر",fontSize=11.sp,color=Color(0xFF675D4A))
    Text(q.riskLevel,fontSize=11.sp,color=if(q.riskLevel=="مرتفع")Color(0xFFB42318) else Color(0xFF8A6418),fontWeight=FontWeight.Bold)
   }
   Text("نموذج تدريبي افتراضي - لا يمثل مستنداً حقيقياً",fontSize=9.sp,color=Color(0xFF8A806D))
  }
 }
}
@Composable private fun DocumentLine(label:String,value:String){
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.Top){
  Text(label,fontSize=11.sp,color=Color(0xFF76664A),modifier=Modifier.weight(.38f))
  Text(value,fontSize=12.sp,color=Color(0xFF263D37),fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(.62f))
 }
}
\n@Composable private fun Quiz(p:PaddingValues,cat:String,save:(Q,Int)->Unit,home:()->Unit){
 val list=remember(cat){if(cat=="all")Bank.qs else Bank.qs.filter{it.cat==cat}}
 var index by remember(cat){mutableIntStateOf(0)}
 var choice by remember(cat,index){mutableIntStateOf(-1)}
 var done by remember(cat,index){mutableStateOf(false)}
 if(list.isEmpty())return
 val q=list[index.coerceIn(0,list.lastIndex)]
 Column(Modifier.fillMaxSize().padding(p).padding(14.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(q.group,color=teal,fontWeight=FontWeight.Bold);Text("السؤال "+(index+1)+" من "+list.size,color=Color.Gray,fontSize=12.sp)}
  LinearProgressIndicator(progress={(index+1f)/list.size},modifier=Modifier.fillMaxWidth())
  LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(9.dp)){
   item{Text(q.title,fontSize=21.sp,fontWeight=FontWeight.Bold,color=navy);DocumentPreview(q);Card(colors=CardDefaults.cardColors(containerColor=Color(0xFFEAF1F4))){Column(Modifier.padding(13.dp)){Text("خلفية الحالة",fontWeight=FontWeight.Bold,color=teal);Text(q.case,color=navy,modifier=Modifier.padding(top=5.dp))}};Text(q.ask,fontWeight=FontWeight.SemiBold,color=navy,modifier=Modifier.padding(top=6.dp))}
   items(q.options.indices.toList()){i->
    val isRight=done&&i==q.answer
    val isWrong=done&&choice==i&&i!=q.answer
    Card(Modifier.fillMaxWidth().clickable(enabled=!done){choice=i},border=BorderStroke(if(choice==i||isRight)2.dp else 1.dp,if(isRight)green else if(isWrong)red else if(choice==i)teal else Color.LightGray),colors=CardDefaults.cardColors(containerColor=if(isRight)Color(0xFFEAF6EF) else if(isWrong)Color(0xFFFFEFED) else Color.White),shape=RoundedCornerShape(12.dp)){
     Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){RadioButton(choice==i,{if(!done)choice=i},enabled=!done);Text(q.options[i],Modifier.weight(1f),color=navy)}
    }
   }
   if(done)item{Card(colors=CardDefaults.cardColors(containerColor=if(choice==q.answer)Color(0xFFEAF6EF) else Color(0xFFFFEFED))){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
    Text(if(choice==q.answer)"إجابة صحيحة" else "إجابة خاطئة",color=if(choice==q.answer)green else red,fontWeight=FontWeight.ExtraBold,fontSize=17.sp)
    Text("السبب المحاسبي",fontWeight=FontWeight.Bold,color=navy);Text(q.why,color=navy)
    Divider();Text("الإجراء العملي",fontWeight=FontWeight.Bold,color=teal);Text(q.action,color=navy)
    if(q.docs.isNotEmpty()){Text("المستندات التي تراجعها",fontWeight=FontWeight.Bold,color=teal);q.docs.forEach{Text("• "+it,color=navy,fontSize=12.sp)}}
   }}}
  }
  Button(onClick={if(!done&&choice>=0){done=true;save(q,choice)}else if(index<list.lastIndex)index++ else home()},enabled=done||choice>=0,modifier=Modifier.fillMaxWidth().height(50.dp)){Text(if(!done)"تأكيد الإجابة" else if(index<list.lastIndex)"السؤال التالي" else "إنهاء التدريب")}
 }
}
@Composable private fun Guide(p:PaddingValues){
 val entries=listOf(
 "1. استلام المستندات" to "تأكد من رقم المستند وتاريخه واسم الجهة والمبلغ والعملة والتوقيعات. لا تسجل عملية اعتماداً على كلام شفهي.",
 "2. فحص الاعتماد" to "تحقق من اعتماد صاحب الصلاحية ومن توافق العملية مع سياسة المنشأة والموازنة وحدود الائتمان.",
 "3. المطابقة" to "في المشتريات طابق أمر الشراء والفاتورة وإذن الاستلام. وفي الصرف طابق الطلب والموافقة والمستند المؤيد وإثبات الدفع.",
 "4. تحليل الحساب" to "حدد الحسابات المتأثرة: أصل أو التزام أو حقوق ملكية أو إيراد أو مصروف. حدد هل زاد الحساب أم نقص ثم عين المدين والدائن.",
 "5. التسجيل والترحيل" to "اكتب شرحاً واضحاً ورقم المستند ومرجعه وتاريخه، وتأكد من تساوي إجمالي المدين والدائن.",
 "6. الأرشفة والمتابعة" to "اربط القيد بالمستندات واحفظها وفق سياسة المنشأة وتابع البنود المعلقة حتى تسويتها.",
 "7. أخلاقيات المراجع" to "لا تعدل مستنداً لإخفاء خطأ. وثق الوقائع والأدلة وافصل بين الاشتباه والحكم المثبت."
 )
 LazyColumn(Modifier.fillMaxSize().padding(p),contentPadding=PaddingValues(15.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
  item{Text("دورة العمل المحاسبي اليومية",fontSize=22.sp,fontWeight=FontWeight.Bold,color=navy);Text("خطوات عملية تربط المستند بالتسجيل والمتابعة.",color=Color.Gray)}
  items(entries){(h,b)->Card(colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(14.dp)){Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){Text(h,color=teal,fontWeight=FontWeight.Bold);Text(b,color=navy,lineHeight=22.sp)}}}
  item{Card(colors=CardDefaults.cardColors(containerColor=Color(0xFFFFF5E5))){Text("تنبيه يمني: تختلف المتطلبات الضريبية والإجرائية بحسب النشاط والجهة المختصة ومكان ممارسة النشاط. لا تعتمد نسبة أو نموذجاً ضريبياً قبل الرجوع إلى النص الرسمي الساري وتعليمات الجهة المختصة.",Modifier.padding(14.dp),color=Color(0xFF694500))}}
 }
}
@Composable private fun Progress(p:PaddingValues,total:Int,correct:Int,wrong:Int,practiced:Int){
 val pct=if(total==0)0 else correct*100/total
 LazyColumn(Modifier.fillMaxSize().padding(p),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  item{Card(colors=CardDefaults.cardColors(containerColor=navy),shape=RoundedCornerShape(18.dp)){Column(Modifier.fillMaxWidth().padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally){Text("معدل الإجابات الصحيحة",color=Color.White);Text("$pct%",fontSize=38.sp,color=Color.White,fontWeight=FontWeight.ExtraBold);LinearProgressIndicator(progress={pct/100f},modifier=Modifier.fillMaxWidth())}}}
  item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Metric("إجمالي المحاولات",total.toString(),Modifier.weight(1f));Metric("أسئلة مختلفة",practiced.toString(),Modifier.weight(1f))}}
  item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Metric("صحيحة",correct.toString(),Modifier.weight(1f));Metric("خاطئة",wrong.toString(),Modifier.weight(1f))}}
  item{Text("اقرأ تفسير الإجابة والإجراء العملي والمستندات المطلوبة. الهدف أن تستطيع تبرير قرارك المحاسبي، لا أن تحفظ الخيار الصحيح فقط.",color=navy)}
 }
}
