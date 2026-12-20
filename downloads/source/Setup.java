import java.nio.file.*;
import java.util.*;
import java.io.*;
import java.util.zip.*;
import javax.swing.*;
public class Setup {
 static final String TITLE="Arbuzik Land • Fabric 1.21.11";
 static Map<String,byte[]> files()throws IOException{
  Map<String,byte[]> mods=new LinkedHashMap<>();
  try(ZipInputStream zip=new ZipInputStream(Setup.class.getResourceAsStream("/bundle.zip"))){
   ZipEntry e;byte[] buf=new byte[16384];
   while((e=zip.getNextEntry())!=null){
    String n=e.getName();
    if(!n.matches("mods/[a-zA-Z0-9+_.-]+[.]jar"))continue;
    ByteArrayOutputStream data=new ByteArrayOutputStream();
    int count;while((count=zip.read(buf))!=-1)data.write(buf,0,count);
    mods.put(n.substring(5),data.toByteArray());
   }
  }
  if(mods.size()!=4)throw new IOException("Повреждён установщик.");
  return mods;
 }
 static int install(Path dir)throws IOException{
  if(!Files.isDirectory(dir)||Files.isSymbolicLink(dir))throw new IOException("Выбери обычную папку профиля.");
  Path mods=dir.getFileName()!=null&&dir.getFileName().toString().equalsIgnoreCase("mods")?dir:dir.resolve("mods");
  if(Files.isSymbolicLink(mods))throw new IOException("Папка mods является ссылкой.");
  Map<String,byte[]> add=files();
  Files.createDirectories(mods);
  try(DirectoryStream<Path> ds=Files.newDirectoryStream(mods)){
   for(Path p:ds){
    String name=p.getFileName().toString();
    if(!name.toLowerCase(Locale.ROOT).endsWith(".jar"))continue;
    byte[] b=add.get(name);
    if(b!=null&&!Files.isSymbolicLink(p)&&Files.isRegularFile(p)&&Files.size(p)==b.length&&Arrays.equals(b,Files.readAllBytes(p)))add.remove(name);
    else if(b!=null||name.toLowerCase(Locale.ROOT).matches("(arbuzik-client|fabric-api|hand-shaker|handshaker|handlib)([-_.+].*)?\\.jar"))
      throw new IOException("Возможный конфликт с "+name+". Выбери чистый профиль Fabric 1.21.11 или перенеси старую версию из mods.");
   }
  }
  List<Path> created=new ArrayList<>();
  try{
   for(Map.Entry<String,byte[]> e:add.entrySet()){
    Path p=Files.createFile(mods.resolve(e.getKey()));created.add(p);
    Files.write(p,e.getValue());
    if(!Arrays.equals(Files.readAllBytes(p),e.getValue()))throw new IOException("Ошибка записи "+p);
   }
  }catch(IOException e){for(Path p:created)Files.deleteIfExists(p);throw e;}
  return created.size();
 }
 public static void main(String[] args){
  try{
   JFileChooser picker=new JFileChooser();
   picker.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
   picker.setDialogTitle("Выбери папку игры профиля Fabric 1.21.11");
   String app=System.getenv("APPDATA");
   if(app!=null)picker.setCurrentDirectory(new File(app,".minecraft"));
   if(picker.showOpenDialog(null)!=JFileChooser.APPROVE_OPTION)return;
   Path dir=picker.getSelectedFile().toPath();
   String msg="Закрой Minecraft. Установить в профиль\n"+dir+"\n\nArbuzik Client 0.1.0, Fabric API 0.141.7, HandShaker 7.0.1 и HandLib 0.0.2?\nHandShaker передаёт серверу список модов для проверки.\nНужны Fabric Loader для 1.21.11 и Java 21. Они устанавливаются отдельно.";
   if(JOptionPane.showConfirmDialog(null,msg,TITLE,JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
   int count=install(dir);
   JOptionPane.showMessageDialog(null,"Все 4 мода проверены. Добавлено файлов: "+count+".\nЗапусти профиль Fabric 1.21.11 и зайди на сервер.",TITLE,JOptionPane.INFORMATION_MESSAGE);
  }catch(Exception e){JOptionPane.showMessageDialog(null,e.getMessage(),TITLE,JOptionPane.ERROR_MESSAGE);}
 }
}
