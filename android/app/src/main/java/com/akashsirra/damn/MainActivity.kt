package com.akashsirra.damn

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

@Composable private fun MotionButton(label:String, enabled:Boolean, busy:Boolean=false, modifier:Modifier=Modifier, onClick:()->Unit) {
    val interaction=remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed)0.95f else 1f, spring(dampingRatio=0.64f,stiffness=480f),label="press")
    Button(onClick=onClick,enabled=enabled,interactionSource=interaction,
        modifier=modifier.graphicsLayer { scaleX=scale;scaleY=scale }.height(56.dp),
        shape=RoundedCornerShape(22.dp),
        colors=ButtonDefaults.buttonColors(containerColor=Pink,contentColor=Night,disabledContainerColor=Color(0xFF49384C),disabledContentColor=Muted)) {
        AnimatedContent(targetState=busy,transitionSpec={fadeIn(tween(160)) togetherWith fadeOut(tween(100))},label="button state"){loading->
            if(loading) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp,color=Night)
                Text("Connecting…",fontWeight=FontWeight.SemiBold)
            } else Text(label,fontWeight=FontWeight.Bold,fontSize=16.sp)
        }
    }
}

@Composable private fun ConversationMark() {
    var lifted by remember { mutableStateOf(false) }
    val shift by animateFloatAsState(if(lifted)1f else 0f,spring(dampingRatio=0.52f,stiffness=230f),label="bubble lift")
    val scope=rememberCoroutineScope()
    var reset by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    Box(Modifier.size(102.dp).semantics{contentDescription="Conversation bubbles. Tap to animate."}.clickable{
        reset?.cancel();lifted=true
        reset=scope.launch{delay(420);lifted=false}
    },contentAlignment=Alignment.Center){
        Canvas(Modifier.fillMaxSize()){
            val w=size.width;val h=size.height
            drawCircle(Brush.radialGradient(listOf(Color(0xFF49334E),Color.Transparent),center=Offset(w*.55f,h*.5f),radius=w*.62f),radius=w*.5f)
            drawRoundRect(Color(0xFF49334E),topLeft=Offset(w*.08f,h*(.18f-.07f*shift)),size=Size(w*.63f,h*.39f),cornerRadius=CornerRadius(w*.16f))
            for(i in 0..2)drawCircle(Pink,radius=w*.035f,center=Offset(w*(.24f+i*.14f),h*(.375f-.07f*shift)))
            drawRoundRect(Pink,topLeft=Offset(w*.36f,h*(.48f+.04f*shift)),size=Size(w*.56f,h*.36f),cornerRadius=CornerRadius(w*.14f))
            drawLine(Night,Offset(w*.53f,h*(.65f+.04f*shift)),Offset(w*.62f,h*(.73f+.04f*shift)),strokeWidth=w*.035f)
            drawLine(Night,Offset(w*.62f,h*(.73f+.04f*shift)),Offset(w*.76f,h*(.59f+.04f*shift)),strokeWidth=w*.035f)
        }
    }
}

@Composable private fun MotionField(value:String,onChange:(String)->Unit,label:String,enabled:Boolean=true,password:Boolean=false){
    var focused by remember{mutableStateOf(false)}
    var visible by remember{mutableStateOf(false)}
    val focus by animateFloatAsState(if(focused)1f else 0f,tween(180),label="field focus")
    val shape=RoundedCornerShape(19.dp)
    OutlinedTextField(value,onChange,label={Text(label)},singleLine=true,enabled=enabled,
        visualTransformation=if(password&&!visible)PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon=if(password){{TextButton(onClick={visible=!visible},enabled=enabled){Text(if(visible)"Hide" else "Show",fontSize=12.sp)}}}else null,
        modifier=Modifier.fillMaxWidth().testTag("auth-field-$label").onFocusChanged{focused=it.isFocused},
        shape=shape,colors=OutlinedTextFieldDefaults.colors(
            focusedContainerColor=Color(0xFF302638),unfocusedContainerColor=CardColor,
            focusedBorderColor=Pink,unfocusedBorderColor=Color(0xFF524258).copy(alpha=.6f+.4f*focus),
            focusedLabelColor=Pink,unfocusedLabelColor=Muted))
}

@Composable private fun SignIn(onSignedIn:(Api,Session)->Unit) {
    var server by remember { mutableStateOf(BuildConfig.DEFAULT_PREVIEW_ORIGIN) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var register by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var settings by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=22.dp,vertical=24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text("damn.",fontSize=52.sp,fontWeight=FontWeight.Black,color=Pink,modifier=Modifier.weight(1f))
            ConversationMark()
        }
        Text("Your people.\nYour little world.",fontSize=30.sp,lineHeight=36.sp,fontWeight=FontWeight.Bold)
        Text("A SPACE FOR YOUR PEOPLE",color=Muted,fontSize=11.sp,letterSpacing=1.8.sp)
        Surface(shape=RoundedCornerShape(30.dp),color=Color(0xFF201A29),border=BorderStroke(1.dp,Color(0xFF392C40)),modifier=Modifier.fillMaxWidth()){
            Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                AnimatedContent(targetState=register,transitionSpec={
                    (fadeIn(tween(200))+slideInVertically{it/4}) togetherWith (fadeOut(tween(120))+slideOutVertically{-it/4})
                },label="auth mode"){create->
                    Text(if(create)"Make it yours." else "Welcome back.",fontSize=26.sp,fontWeight=FontWeight.Bold)
                }
                Text(if(register)"Start your little world." else "Pick up where you left off.",color=Muted,fontSize=14.sp)
                MotionField(username,{username=it.take(128)},"Username",!busy)
                MotionField(password,{password=it.take(100)},"Password",!busy,true)
                AnimatedVisibility(visible=error.isNotBlank(),enter=fadeIn()+slideInVertically{it/3},exit=fadeOut()){
                    Surface(color=Color(0xFF412730),shape=RoundedCornerShape(14.dp)){
                        Text(error,color=MaterialTheme.colorScheme.error,fontSize=13.sp,modifier=Modifier.fillMaxWidth().padding(12.dp))
                    }
                }
                MotionButton(if(register)"Create account" else "Sign in",!busy&&username.isNotBlank()&&password.isNotBlank(),busy,Modifier.fillMaxWidth()){
                    busy=true;error=""
                    scope.launch {
                        try {val client=Api(server);val login=client.signIn(username.trim(),password,register);password="";onSignedIn(client,login)}
                        catch(e:CancellationException){throw e}
                        catch(e:Exception){error=if(e is java.io.IOException)"Unable to reach the server. If the hosted preview was idle, wait a minute and try again. For a local preview, check Connection settings." else e.message?.take(180)?:"Connection failed."}
                        finally{busy=false}
                    }
                }
                TextButton(onClick={register=!register;error=""},enabled=!busy,modifier=Modifier.align(Alignment.CenterHorizontally)){
                    Text(if(register)"Already have an account? Sign in" else "New here? Create an account")
                }
                HorizontalDivider(color=Color(0xFF49374E))
                TextButton(onClick={settings=!settings},enabled=!busy,modifier=Modifier.fillMaxWidth()){
                    Text(if(settings)"Hide connection settings" else "Connection settings  ›")
                }
                AnimatedVisibility(visible=settings,enter=fadeIn()+androidx.compose.animation.expandVertically(),exit=fadeOut()+androidx.compose.animation.shrinkVertically()){
                    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                        MotionField(server,{server=it.take(300)},"Preview server URL",!busy)
                        Text("Use your own trusted HTTPS server or the local Termux preview.",color=Muted,fontSize=12.sp)
                    }
                }
            }
        }
        Text("Native preview · Text messages are not end-to-end encrypted. Session credentials stay in memory.",color=Muted,fontSize=12.sp,modifier=Modifier.padding(horizontal=6.dp))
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
    val person=selected
    LaunchedEffect(api,s,foreground,person?.id) {
        if(!foreground || person!=null)return@LaunchedEffect
        pollPreview(5000, {
            people=api.contacts(s);refreshed=true;error=""
        }, { e -> error=e.message?.take(180) ?: "Connection failed." })
    }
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
            OutlinedTextField(addName,{addName=it.take(32)},label={Text("Add by username")},singleLine=true,modifier=Modifier.weight(1f).testTag("contact-username"),enabled=!adding)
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
    var confirmedRevision by remember {mutableStateOf(0L)}
    val scope=rememberCoroutineScope()
    val list=rememberLazyListState()
    LaunchedEffect(api,s,p.id,foreground){
        if(!foreground)return@LaunchedEffect
        pollPreview(3000, {
            val startedAt=confirmedRevision
            val snapshot=api.history(s,p)
            messages=acceptPreviewSnapshot(messages,snapshot,startedAt,confirmedRevision)
            refreshed=true;loadError=""
        }, { e -> loadError=e.message?.take(180)?:"Could not refresh messages." })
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
                Row(Modifier.fillMaxWidth().animateItem(),horizontalArrangement=if(own)Arrangement.End else Arrangement.Start){
                    Surface(color=if(own)Pink else CardColor,contentColor=if(own)Night else Ink,shape=RoundedCornerShape(20.dp),modifier=Modifier.widthIn(max=280.dp)){
                        Text(m.content,modifier=Modifier.padding(horizontal=15.dp,vertical=12.dp),fontSize=16.sp)
                    }
                }
            }
        }
        if(sendError.isNotBlank())Text(sendError,color=MaterialTheme.colorScheme.error,fontSize=12.sp)
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedTextField(draft,{draft=it.take(4000)},placeholder={Text("Say something…")},maxLines=4,modifier=Modifier.weight(1f).testTag("message-draft"),enabled=!sending)
            MotionButton(label=if(sending)"…" else "Send",enabled=!sending&&draft.isNotBlank()){
                sending=true;sendError=""
                scope.launch {
                    try{
                        val confirmed=api.send(s,p,draft)
                        confirmedRevision++
                        messages=appendConfirmedPreviewItem(messages,confirmed,Message::id)
                        draft=""
                    }
                    catch(e:CancellationException){throw e}
                    catch(e:Exception){sendError="Send not confirmed. Check conversation before retrying. "+(e.message?.take(100)?:"")}
                    finally{sending=false}
                }
            }
        }
        Text("Text only · not end-to-end encrypted",color=Muted,fontSize=11.sp,modifier=Modifier.padding(top=8.dp))
    }
}
