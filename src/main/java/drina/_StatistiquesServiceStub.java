package drina;

/** Stub client (proxy) : transforme chaque appel Java en requete IIOP. */
public class _StatistiquesServiceStub extends org.omg.CORBA.portable.ObjectImpl implements StatistiquesService {

    public StatEspece[] getStatistiquesCaptures() {
        org.omg.CORBA.portable.InputStream $in = null;
        try {
            org.omg.CORBA.portable.OutputStream $out = _request("getStatistiquesCaptures", true);
            $in = _invoke($out);
            StatEspece[] $result = StatEspeceSeqHelper.read($in);
            return $result;
        } catch (org.omg.CORBA.portable.ApplicationException $ex) {
            $in = $ex.getInputStream();
            String _id = $ex.getId();
            throw new org.omg.CORBA.MARSHAL(_id);
        } catch (org.omg.CORBA.portable.RemarshalException $rm) {
            return getStatistiquesCaptures();
        } finally {
            _releaseReply($in);
        }
    }

    public int getTotalCaptures() {
        org.omg.CORBA.portable.InputStream $in = null;
        try {
            org.omg.CORBA.portable.OutputStream $out = _request("getTotalCaptures", true);
            $in = _invoke($out);
            int $result = $in.read_long();
            return $result;
        } catch (org.omg.CORBA.portable.ApplicationException $ex) {
            $in = $ex.getInputStream();
            String _id = $ex.getId();
            throw new org.omg.CORBA.MARSHAL(_id);
        } catch (org.omg.CORBA.portable.RemarshalException $rm) {
            return getTotalCaptures();
        } finally {
            _releaseReply($in);
        }
    }

    private static String[] __ids = {"IDL:drina/StatistiquesService:1.0"};

    public String[] _ids() { return (String[]) __ids.clone(); }

    private void readObject(java.io.ObjectInputStream s) throws java.io.IOException {
        String str = s.readUTF();
        String[] args = null;
        java.util.Properties props = null;
        org.omg.CORBA.Object obj = org.omg.CORBA.ORB.init(args, props).string_to_object(str);
        org.omg.CORBA.portable.Delegate delegate = ((org.omg.CORBA.portable.ObjectImpl) obj)._get_delegate();
        _set_delegate(delegate);
    }

    private void writeObject(java.io.ObjectOutputStream s) throws java.io.IOException {
        String[] args = null;
        java.util.Properties props = null;
        String str = org.omg.CORBA.ORB.init(args, props).object_to_string(this);
        s.writeUTF(str);
    }
}
