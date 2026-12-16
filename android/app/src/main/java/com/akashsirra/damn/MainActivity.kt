package com.akashsirra.damn

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Night = Color(0xFF15121C)
private val CardColor = Color(0xFF26212F)
private val Pink = Color(0xFFF1BDD9)
private val Muted = Color(0xFFBDB0C4)
private val Ink = Color(0xFFF8F0F8)
private val Theme = darkColorScheme(primary=Pink,onPrimary=Night,background=Night,surface=CardColor,onSurface=Ink,onBackground=Ink,secondary=Muted,error=Color(0xFFFFB4AB))

class MainActivity : ComponentActivity() {
    private var foreground by mutableStateOf(false)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Allow screenshots in debug builds for device testing.
        if ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        setContent {
            MaterialTheme(colorScheme=Theme) {
                Surface(Modifier.fillMaxSize(),color=Night) {
                    Box(Modifier.safeDrawingPadding().imePadding()) { Damn(foreground) }
                }
            }
        }
    }
    override fun onStart(){super.onStart();foreground=true}
    override fun onStop(){foreground=false;super.onStop()}
}

@Composable private fun Damn(foreground: Boolean) {
    var api by remember { mutableStateOf<Api?>(null) }
    var session by remember { mutableStateOf<Session?>(null) }
    val s=session
    val a=api
    if(s==null || a==null) SignIn { client,login -> api=client;session=login }
    else key(s.token) {
        Messenger(a,s,foreground) { session=null;api=null }
    }
}

@Composable private fun SignIn(onSignedIn:(Api,Session)->Unit) {
    var server by remember { mutableStateOf("http://127.0.0.1:4000") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var register by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(28.dp))
        Text("damn.",fontSize=50.sp,fontWeight=FontWeight.Black,color=Pink)
        Text("Your people.\nYour little world.",fontSize=30.sp,lineHeight=36.sp,fontWeight=FontWeight.Bold)
        Text("NATIVE PREVIEW  /  01",color=Muted,fontSize=12.sp)
        Spacer(Modifier.height(14.dp))
        Text(if(register) "Create your account" else "Welcome back",fontSize=23.sp,fontWeight=FontWeight.SemiBold)
        OutlinedTextField(server,{server=it.take(300)},label={Text("Preview server URL")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
        Text("Use your own HTTPS server, or Termux on this phone. Never enter credentials on an untrusted server.",color=Muted,fontSize=12.sp)
        OutlinedTextField(username,{username=it.take(128)},label={Text("Username")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(password,{password=it.take(100)},label={Text("Password")},visualTransformation=PasswordVisualTransformation(),singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
        Button(onClick={
            busy=true;error=""
            scope.launch {
                try { val client=Api(server); val login=client.signIn(username.trim(),password,register);password="";onSignedIn(client,login) }
                catch(e:CancellationException){throw e}
                catch(e:Exception){error=e.message?.take(180) ?: "Connection failed."}
                finally{busy=false}
            }
        },enabled=!busy&&username.isNotBlank()&&password.isNotBlank(),modifier=Modifier.fillMaxWidth().height(54.dp)) {
            Text(if(busy)"Connecting…" else if(register)"Create account" else "Sign in")
        }
        TextButton(onClick={register=!register;error=""},enabled=!busy){Text(if(register)"Already have an account? Sign in" else "New here? Create an account")}
        Text("Text messaging preview. Messages are not end-to-end encrypted. Session credentials are held in memory only.",color=Muted,fontSize=12.sp)
    }
}

@Composable private fun Messenger(api:Api,s:Session,foreground:Boolean,logout:()->Unit) {
    var people by remember { mutableStateOf<List<Person>>(emptyList()) }
    var selected by remember { mutableStateOf<Person?>(null) }
    var error by remember { mutableStateOf("") }
    var addName by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var refreshed by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    LaunchedEffect(api,s,foreground) {
        if(!foreground)return@LaunchedEffect
        while(true){
            try { people=api.contacts(s);refreshed=true;error="" }
            catch(e:CancellationException){throw e}
            catch(e:Exception){error=e.message?.take(180) ?: "Connection failed."}
            delay(5000)
        }
    }
    val person=selected
    BackHandler(enabled=person!=null){selected=null}
    if(person!=null) {
        key(person.id){Conversation(api,s,person,foreground){selected=null}}
    } else Column(Modifier.fillMaxSize().padding(horizontal=20.dp,vertical=12.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text("damn.",fontSize=40.sp,color=Pink,fontWeight=FontWeight.Black,modifier=Modifier.weight(1f))
            TextButton(onClick=logout,enabled=!adding){Text("Sign out")}
        }
        Text("YOUR LITTLE WORLD",color=Muted,fontSize=12.sp)
        Spacer(Modifier.height(22.dp))
        Text("Chats",fontSize=29.sp,fontWeight=FontWeight.Bold)
        Text("Hey, "+s.user.username,color=Muted)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedTextField(addName,{addName=it.take(32)},label={Text("Add by username")},singleLine=true,modifier=Modifier.weight(1f),enabled=!adding)
            Button(onClick={
                adding=true;error=""
                scope.launch {
                    try{val p=api.add(s,addName.trim());people=(people+p).distinctBy{it.id};addName="";selected=p}
                    catch(e:CancellationException){throw e}
                    catch(e:Exception){error=e.message?.take(180)?:"Could not add contact."}
                    finally{adding=false}
                }
            },enabled=!adding&&addName.isNotBlank()){Text("Add")}
        }
        Spacer(Modifier.height(12.dp))
        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,fontSize=13.sp)
        Text(if(refreshed&&error.isBlank())"Synced · refreshes while open" else "Connecting to preview server",color=Muted,fontSize=12.sp)
        Spacer(Modifier.height(14.dp))
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            if(people.isEmpty()) item {
                Surface(shape=RoundedCornerShape(24.dp),color=CardColor) {
                    Column(Modifier.fillMaxWidth().padding(24.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text("A little quieter here.",fontSize=21.sp,fontWeight=FontWeight.Bold,color=Pink)
                        Text("Add someone you know by their DAMN username to start a conversation.",color=Muted)
                    }
                }
            }
            items(people,key={it.id}) { p ->
                Surface(shape=RoundedCornerShape(20.dp),color=CardColor,modifier=Modifier.fillMaxWidth().clickable{selected=p}) {
                    Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
                        Avatar(p)
                        Column(Modifier.weight(1f)){Text(p.username,fontSize=18.sp,fontWeight=FontWeight.SemiBold);Text("Open conversation",color=Muted,fontSize=13.sp)}
                        Text("›",fontSize=26.sp,color=Pink)
                    }
                }
            }
        }
        Text("Native preview · text only · no background sync",color=Muted,fontSize=11.sp)
    }
}
@Composable private fun Avatar(p:Person){
    Box(Modifier.size(46.dp).background(Color(0xFF49334E),RoundedCornerShape(18.dp)),contentAlignment=Alignment.Center){
        Text(p.username.take(1).uppercase(),fontSize=22.sp,color=Pink,fontWeight=FontWeight.Bold)
    }
}
@Composable private fun Conversation(api:Api,s:Session,p:Person,foreground:Boolean,back:()->Unit){
    var messages by remember {mutableStateOf<List<Message>>(emptyList())}
    var draft by remember {mutableStateOf("")}
    var sending by remember {mutableStateOf(false)}
    var loadError by remember {mutableStateOf("")}
    var sendError by remember {mutableStateOf("")}
    var refreshed by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val list=rememberLazyListState()
    LaunchedEffect(api,s,p.id,foreground){
        if(!foreground)return@LaunchedEffect
        while(true){
            try{messages=api.history(s,p);refreshed=true;loadError=""}
            catch(e:CancellationException){throw e}
            catch(e:Exception){loadError=e.message?.take(180)?:"Could not refresh messages."}
            delay(3000)
        }
    }
    LaunchedEffect(messages.lastOrNull()?.id){if(messages.isNotEmpty())list.scrollToItem(messages.lastIndex)}
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp,vertical=10.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            TextButton(onClick=back){Text("Back")}
            Avatar(p)
            Column(Modifier.weight(1f)){Text(p.username,fontSize=20.sp,fontWeight=FontWeight.Bold);Text(if(refreshed&&loadError.isBlank())"Synced while open" else "Not synced",color=Muted,fontSize=12.sp)}
        }
        HorizontalDivider(Modifier.padding(vertical=12.dp),color=CardColor)
        if(loadError.isNotBlank())Text(loadError,color=MaterialTheme.colorScheme.error,fontSize=12.sp)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(vertical=8.dp)){
            if(messages.isEmpty())item{Text(if(refreshed)"Start with something simple. Say hi." else "Loading conversation…",color=Muted,modifier=Modifier.padding(14.dp))}
            items(messages,key={it.id}){m->
                val own=m.sender==s.user.id
                Row(Modifier.fillMaxWidth(),horizontalArrangement=if(own)Arrangement.End else Arrangement.Start){
                    Surface(color=if(own)Pink else CardColor,contentColor=if(own)Night else Ink,shape=RoundedCornerShape(20.dp),modifier=Modifier.widthIn(max=280.dp)){
                        Text(m.content,modifier=Modifier.padding(horizontal=15.dp,vertical=12.dp),fontSize=16.sp)
                    }
                }
            }
        }
        if(sendError.isNotBlank())Text(sendError,color=MaterialTheme.colorScheme.error,fontSize=12.sp)
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedTextField(draft,{draft=it.take(4000)},placeholder={Text("Say something…")},maxLines=4,modifier=Modifier.weight(1f),enabled=!sending)
            Button(onClick={
                sending=true;sendError=""
                scope.launch {
                    try{api.send(s,p,draft);draft=""}
                    catch(e:CancellationException){throw e}
                    catch(e:Exception){sendError="Send not confirmed. Check conversation before retrying. "+(e.message?.take(100)?:"")}
                    finally{sending=false}
                }
            },enabled=!sending&&draft.isNotBlank()){Text(if(sending)"…" else "Send")}
        }
        Text("Text only · not end-to-end encrypted",color=Muted,fontSize=11.sp,modifier=Modifier.padding(top=8.dp))
    }
}
