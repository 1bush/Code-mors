import com.codemors.nativeapp.*;
import java.security.SecureRandom;
import java.util.Arrays;
public class KemTest {
  static String hex(byte[] b){ StringBuilder s=new StringBuilder(); for(byte x:b) s.append(String.format("%02x",x)); return s.toString(); }
  public static void main(String[] a) throws Exception {
    // SHAKE256 empty vector (first 32 bytes known)
    byte[] sh = MlKem768.shake256(new byte[0], 32);
    System.out.println("shake256 empty: "+hex(sh));
    String expect="46b9dd2b0ba88d13233b3feb743eeb243fcd52ea";
    System.out.println("shake256 match: "+hex(sh).startsWith(expect));
    int ok=0, tot=0;
    for(int trial=0;trial<5;trial++){
      byte[][] kp = MlKem768.generateKeyPair(new SecureRandom());
      byte[] pk=kp[0], sk=kp[1];
      System.out.println("trial "+trial+" pk="+pk.length+" sk="+sk.length);
      if(pk.length==1184 && sk.length==2400) ok++;
      tot++;
      byte[][] enc = MlKem768.encap(pk, new SecureRandom());
      byte[] ct=enc[0], ss=enc[1];
      System.out.println("  ct="+ct.length+" ss="+ss.length);
      if(ct.length==1088 && ss.length==32) ok++;
      tot++;
      byte[] ss2 = MlKem768.decap(ct, sk);
      boolean match = Arrays.equals(ss, ss2);
      System.out.println("  decap match: "+match);
      if(match) ok++;
      tot++;
      // tamper ct
      byte[] bad = ct.clone(); bad[0]^=1;
      byte[] ssBad = MlKem768.decap(bad, sk);
      boolean diff = !Arrays.equals(ss, ssBad);
      System.out.println("  tamper rejected (ss differs): "+diff);
      if(diff) ok++;
      tot++;
    }
    System.out.println("KEMTEST "+ok+"/"+tot);
    if(ok!=tot) System.exit(1);
  }
}
