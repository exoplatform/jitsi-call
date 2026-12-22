var xmlHttp = new XMLHttpRequest();
xmlHttp.open("GET", "../portal/rest/jitsi/resources/version", false); // false for synchronous request
xmlHttp.send(null);
var resorcesVersion = xmlHttp.responseText;

// Browsers keep the scripts for long: call.js is loaded under the version the
// call page gave to this script
var scriptsVersion = document.currentScript.src.split("?")[1] || "";

/* RequireJS config */
var require = {
  baseUrl : "/portal/scripts/" + resorcesVersion,
  waitSeconds : 60,
  paths : {
    "call" : "../../../jitsi/js/call.js?" + scriptsVersion,
    "app" : "../../../jitsi/jitsi/js/jitsi-app.bundle"
  }
};

var bootstrap = document.createElement('script');
bootstrap.setAttribute('src', require.baseUrl + "/SHARED/bootstrap.js");
document.head.append(bootstrap);


