import com.codemors.nativeapp.*;
import java.io.File;
import java.io.FileWriter;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.util.Arrays;
public class AdvancedTest2 {
  static String hex(byte[] b){ StringBuilder s=new StringBuilder(); for(byte x:b) s.append(String.format("%02x",x)); return s.toString(); }
  public static void main(String[] a) throws Exception {
    int ok=0, tot=0;
    byte[] root = new byte[32]; new SecureRandom().nextBytes(root);
    KeyPair bobDh = DhRatchet.newEphemeral();
    PfsSession.Session alice = PfsSession.initInitiator(root, bobDh.getPublic(), null);
    PfsSession.Session bob = PfsSession.initResponder(root, bobDh, alice.dhSelf.getPublic(), null);
    boolean sameCk = Arrays.equals(alice.ckSend, bob.ckRecv);
    System.out.println("PFS classic ck agree="+sameCk); if(sameCk) ok++; tot++;
    byte[] mkA = PfsSession.nextSendKey(alice);
    byte[] mkB = PfsSession.nextRecvKey(bob);
    boolean sameMk = Arrays.equals(mkA, mkB);
    System.out.println("PFS msgKey agree="+sameMk); if(sameMk) ok++; tot++;
    byte[] ss = new byte[32]; new SecureRandom().nextBytes(ss);
    KeyPair bobDh2 = DhRatchet.newEphemeral();
    PfsSession.Session alice2 = PfsSession.initInitiator(root, bobDh2.getPublic(), ss);
    PfsSession.Session bob2 = PfsSession.initResponder(root, bobDh2, alice2.dhSelf.getPublic(), ss);
    boolean pqAgree = Arrays.equals(alice2.ckSend, bob2.ckRecv);
    boolean pqDiff = !Arrays.equals(alice2.ckSend, alice.ckSend);
    System.out.println("PFS PQ ck agree="+pqAgree+" differsFromClassic="+pqDiff); if(pqAgree && pqDiff) ok++; tot++;
    byte[] oldCk = bob.ckRecv.clone();
    KeyPair newAliceDh = DhRatchet.newEphemeral();
    PfsSession.rotateOnNewPeerKey(bob, newAliceDh.getPublic(), null);
    boolean rotated = bob.ckRecv != null && !Arrays.equals(bob.ckRecv, oldCk);
    System.out.println("PFS rotate changes ck="+rotated); if(rotated) ok++; tot++;
    File tmp = File.createTempFile("cmtest",".tmp");
    try (FileWriter w = new FileWriter(tmp)) { w.write("sekret"); }
    boolean existed = tmp.exists() && tmp.length()>0;
    boolean deleted = SecurePinning.secureDelete(tmp);
    System.out.println("secureDelete existed="+existed+" deleted="+deleted+" stillExists="+tmp.exists());
    if(deleted && !tmp.exists()) ok++; tot++;
    String fp = SecurePinning.fingerprintDer("test-der".getBytes("UTF-8"));
    boolean fpOk = fp.length()==64;
    System.out.println("fingerprint sha256 hex len="+fp.length()+" ok="+fpOk); if(fpOk) ok++; tot++;
    System.out.println("ADVANCEDTEST2 "+ok+"/"+tot);
    if(ok!=tot) System.exit(1);
  }
}
