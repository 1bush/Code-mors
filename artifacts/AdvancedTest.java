import com.codemors.nativeapp.*;
import java.io.File;
import java.io.FileWriter;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.util.Arrays;
public class AdvancedTest {
  static String hex(byte[] b){ StringBuilder s=new StringBuilder(); for(byte x:b) s.append(String.format("%02x",x)); return s.toString(); }
  public static void main(String[] a) throws Exception {
    int ok=0, tot=0;
    // PFS: Alice initiator / Bob responder - same ck
    byte[] root = new byte[32]; new SecureRandom().nextBytes(root);
    KeyPair bobDh = DhRatchet.newEphemeral();
    PfsSession.Session alice = PfsSession.initInitiator(root, bobDh.getPublic(), null);
    PfsSession.Session bob = PfsSession.initResponder(root, bobDh, alice.dhSelf.getPublic(), null);
    boolean sameCk = Arrays.equals(alice.ckSend, bob.ckRecv);
    System.out.println("PFS classic ck agree="+sameCk);
    if(sameCk) ok++;
    tot++;
    byte[] mkA = PfsSession.nextSendKey(alice);
    byte[] mkB = PfsSession.nextRecvKey(bob);
    boolean sameMk = Arrays.equals(mkA, mkB);
    System.out.println("PFS msgKey agree="+sameMk);
    if(sameMk) ok++;
    tot++;
    // PQ variant: both use same ssPQ -> agree; differs from classic
    byte[] ss = new byte[32]; new SecureRandom().nextBytes(ss);
    KeyPair bobDh2 = DhRatchet.newEphemeral();
    PfsSession.Session alice2 = PfsSession.initInitiator(root, bobDh2.getPublic(), ss);
    PfsSession.Session bob2 = PfsSession.initResponder(root, bobDh2, alice2.dhSelf.getPublic(), ss);
    boolean pqAgree = Arrays.equals(alice2.ckSend, bob2.ckRecv);
    boolean pqDiff = !Arrays.equals(alice2.ckSend, alice.ckSend);
    System.out.println("PFS PQ ck agree="+pqAgree+" differsFromClassic="+pqDiff);
    if(pqAgree && pqDiff) ok++;
    tot++;
    // rotate: new peer key -> ckRecv changes, forward secrecy (old ck not derivable from new)
    byte[] oldCk = bob.ckRecv.clone();
    KeyPair newAliceDh = DhRatchet.newEphemeral();
    PfsSession.rotateOnNewPeerKey(bob, newAliceDh.getPublic(), null);
    boolean rotated = bob.ckRecv != null && !Arrays.equals(bob.ckRecv, oldCk);
    System.out.println("PFS rotate changes ck="+rotated);
    if(rotated) ok++;
    tot++;
    // secure delete roundtrip on temp file
    File tmp = File.createTempFile("cmtest",".tmp");
    try (FileWriter w = new FileWriter(tmp)) { w.write("sekret"); }
    boolean existed = tmp.exists() && tmp.length()>0;
    boolean deleted = SecurePinning.secureDelete(tmp);
    System.out.println("secureDelete existed="+existed+" deleted="+deleted+" stillExists="+tmp.exists());
    if(deleted && !tmp.exists()) ok++;
    tot++;
    // onion v3 format (56 chars base32 lowercase) from 32B key
    byte[] ed32 = new byte[32]; new SecureRandom().nextBytes(ed32);
    String onion = TorOnion.onionV3(hex(ed32));
    boolean fmt = onion.length()==56 && onion.matches("[a-z2-7]{56}");
    System.out.println("onionV3 len="+onion.length()+" fmt="+fmt+" val="+onion);
    if(fmt) ok++;
    tot++;
    // fingerprint of dummy der
    String fp = SecurePinning.fingerprintDer("test-der".getBytes("UTF-8"));
    boolean fpOk = fp.length()==64;
    System.out.println("fingerprint sha256 hex len="+fp.length()+" ok="+fpOk);
    if(fpOk) ok++;
    tot++;
    System.out.println("ADVANCEDTEST "+ok+"/"+tot);
    if(ok!=tot) System.exit(1);
  }
}
