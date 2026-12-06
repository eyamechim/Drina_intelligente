package drina;

/** Skeleton serveur : recoit la requete IIOP et appelle la methode Java de l'implementation. */
public abstract class StatistiquesServicePOA extends org.omg.PortableServer.Servant
        implements StatistiquesServiceOperations, org.omg.CORBA.portable.InvokeHandler {

    private static java.util.Hashtable _methods = new java.util.Hashtable();

    static {
        _methods.put("getStatistiquesCaptures", Integer.valueOf(0));
        _methods.put("getTotalCaptures", Integer.valueOf(1));
    }

    public org.omg.CORBA.portable.OutputStream _invoke(String $method,
            org.omg.CORBA.portable.InputStream in, org.omg.CORBA.portable.ResponseHandler $rh) {
        org.omg.CORBA.portable.OutputStream out = null;
        Integer __method = (Integer) _methods.get($method);
        if (__method == null) {
            throw new org.omg.CORBA.BAD_OPERATION(0, org.omg.CORBA.CompletionStatus.COMPLETED_MAYBE);
        }
        switch (__method.intValue()) {
            case 0: {
                StatEspece[] $result = this.getStatistiquesCaptures();
                out = $rh.createReply();
                StatEspeceSeqHelper.write(out, $result);
                break;
            }
            case 1: {
                int $result = this.getTotalCaptures();
                out = $rh.createReply();
                out.write_long($result);
                break;
            }
            default:
                throw new org.omg.CORBA.BAD_OPERATION(0, org.omg.CORBA.CompletionStatus.COMPLETED_MAYBE);
        }
        return out;
    }

    private static String[] __ids = {"IDL:drina/StatistiquesService:1.0"};

    public String[] _all_interfaces(org.omg.PortableServer.POA poa, byte[] objectId) {
        return (String[]) __ids.clone();
    }

    public StatistiquesService _this() {
        return StatistiquesServiceHelper.narrow(super._this_object());
    }

    public StatistiquesService _this(org.omg.CORBA.ORB orb) {
        return StatistiquesServiceHelper.narrow(super._this_object(orb));
    }
}
