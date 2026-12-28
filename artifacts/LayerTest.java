import com.codemors.nativeapp.*;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.util.Arrays;
public class LayerTest {
  static String hex(byte[] b){ StringBuilder s=new StringBuilder(); for(byte x:b) s.append(String.format("%02x",x)); return s.toString(); }
  public static void main(String[] a) throws Exception {
    int ok=0, tot=0;
    // RFC8439 AEAD test vector (key/nonce/plaintext from RFC) via XChaCha with fixed? XChaCha uses random nonce; test roundtrip + tamper instead
    byte[] key = new byte[32]; new SecureRandom().nextBytes(key);
    byte[] ad = "CM2|test".getBytes("UTF-8");
    byte[] pt = "mesazh sekret test 123".getBytes("UTF-8");
    byte[] blob = XChaCha.encrypt(key, pt, ad, new SecureRandom());
    System.out.println("xchacha blob="+blob.length+" expect="+(40+pt.length));
    if(blob.length==40+pt.length) ok++;
    tot++;
    byte[] dec = XChaCha.decrypt(key, blob, ad);
    boolean rt = dec!=null && Arrays.equals(dec, pt);
    System.out.println("xchacha roundtrip="+rt+" dec="+(dec==null?"null":new String(dec,"UTF-8")));
    if(rt) ok++;
    tot++;
    byte[] bad = blob.clone(); bad[bad.length-1]^=1;
    byte[] decBad = XChaCha.decrypt(key, bad, ad);
    boolean rej = decBad==null;
    System.out.println("xchacha tamper rejected="+rej);
    if(rej) ok++;
    tot++;
    byte[] decBadAd = XChaCha.decrypt(key, blob, "wrong".getBytes("UTF-8"));
    boolean rejAd = decBadAd==null;
    System.out.println("xchacha wrong AD rejected="+rejAd);
    if(rejAd) ok++;
    tot++;
    // DH ratchet step both sides agree
    KeyPair aliceEph = DhRatchet.newEphemeral();
    KeyPair bobEph = DhRatchet.newEphemeral();
    byte[] dhA = DhRatchet.ecdh(aliceEph.getPrivate(), bobEph.getPublic());
    byte[] dhB = DhRatchet.ecdh(bobEph.getPrivate(), aliceEph.getPublic());
    System.out.println("dh agree="+Arrays.equals(dhA,dhB));
    if(Arrays.equals(dhA,dhB)) ok++;
    tot++;
    byte[] rk0 = new byte[32]; new SecureRandom().nextBytes(rk0);
    byte[][] s1 = DhRatchet.rootStep(rk0, dhA, null);
    byte[][] s2 = DhRatchet.rootStep(rk0, dhB, null);
    boolean rootAgree = Arrays.equals(s1[0],s2[0]) && Arrays.equals(s1[1],s2[1]);
    System.out.println("rootStep agree (no PQ)="+rootAgree);
    if(rootAgree) ok++;
    tot++;
    byte[] ssSame = new byte[32]; new SecureRandom().nextBytes(ssSame);
    byte[][] p1 = DhRatchet.rootStep(rk0, dhA, ssSame);
    byte[][] p2 = DhRatchet.rootStep(rk0, dhB, ssSame);
    boolean pqAgree = Arrays.equals(p1[0],p2[0]) && !Arrays.equals(p1[0],s1[0]);
    System.out.println("rootStep PQ agree+differs from classic="+pqAgree);
    if(pqAgree) ok++;
    tot++;
    byte[][] c1 = DhRatchet.chainStep(s1[1]);
    System.out.println("chainStep mk/nck lens="+c1[0].length+"/"+c1[1].length);
    if(c1[0].length==32 && c1[1].length==32) ok++;
    tot++;
    System.out.println("LAYERTEST "+ok+"/"+tot);
    if(ok!=tot) System.exit(1);
  }
}
